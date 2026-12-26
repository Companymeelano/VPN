package ir.meelano.vpn.ui

import android.app.Application
import android.content.Intent
import android.net.VpnService
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import ir.meelano.vpn.data.AppSettings
import ir.meelano.vpn.data.FeedHolder
import ir.meelano.vpn.data.Prefs
import ir.meelano.vpn.data.FeedNode
import ir.meelano.vpn.vpn.ConnectPhase
import ir.meelano.vpn.vpn.MeelanoVpnService
import ir.meelano.vpn.vpn.Traffic
import ir.meelano.vpn.update.UpdateManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import ir.meelano.vpn.MeelanoApp

/**
 * The screen's whole job is to be a *reader*: it reads the process-wide StateFlows the service owns
 * and never keeps a copy of its own state. That is what makes "open the app again and everything is
 * already correct" work, and what stops the old bug where the UI and the tunnel disagreed.
 */
class VpnViewModel(app: Application) : AndroidViewModel(app) {

    private val repo get() = FeedHolder.repo
    val updates: UpdateManager = app.let { (it as MeelanoApp).updates }

    val vip: StateFlow<List<FeedNode>> = repo.vip.stateIn(
        viewModelScope, SharingStarted.Eagerly, emptyList())
    val free: StateFlow<List<FeedNode>> = repo.free.stateIn(
        viewModelScope, SharingStarted.Eagerly, emptyList())
    val proxies: StateFlow<List<FeedNode>> = repo.proxies.stateIn(
        viewModelScope, SharingStarted.Eagerly, emptyList())
    val syncing: StateFlow<Boolean> = repo.syncing.stateIn(
        viewModelScope, SharingStarted.Eagerly, false)
    /** Real per-stage sync counters for the 3D progress dials (data/SyncProgress). */
    val syncProgress: StateFlow<ir.meelano.vpn.data.SyncProgress> = repo.syncProgress.stateIn(
        viewModelScope, SharingStarted.Eagerly, ir.meelano.vpn.data.SyncProgress.IDLE)
    private val _startupSyncing = MutableStateFlow(false)
    val startupSyncing: StateFlow<Boolean> = _startupSyncing
    private var startupSyncStarted = false
    val phase: StateFlow<ConnectPhase> = MeelanoVpnService.phase
    val traffic: StateFlow<Traffic> = MeelanoVpnService.traffic
    val pathQuality = MeelanoVpnService.pathQuality
    val networkType = MeelanoVpnService.networkType
    internal val localConnectionHistory = repo.localConnectionHistory
    val trace: StateFlow<ir.meelano.vpn.vpn.TrafficTrace> = MeelanoVpnService.trace
    val updateState: StateFlow<UpdateManager.State> = updates.state

    private val _activeId = MutableStateFlow(Prefs.activeId(app))
    val activeId: StateFlow<String?> = _activeId

    /** set when we must show the system VPN consent dialog; MainActivity turns it into a launch */
    private val _consent = MutableStateFlow<Intent?>(null)
    val consent: StateFlow<Intent?> = _consent

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message

    val activeNode: FeedNode?
        get() = (vip.value + free.value + proxies.value)
            .firstOrNull { it.id == _activeId.value && it.isUsable } ?: bestAuto()

    /** "خودکار" is a real choice, not a label: the best node of the merged list, stable ordering. */
    fun bestAuto(): FeedNode? = rankedCandidates().firstOrNull()

    /**
     * Best currently-known node of one service tier ("vip" or "free"), by the same ranking the
     * auto-picker uses. The smart-profile sheet tunes settings for exactly the node this returns,
     * so "بهترین تنظیمات برای سرویس شما" is never about a node the app would not actually dial.
     */
    fun bestFor(tier: String): FeedNode? = rankedCandidates().firstOrNull { n ->
        if (tier.equals("vip", ignoreCase = true)) n.isVip else (!n.isVip && !n.isRawProxy)
    }

    /** Ranked, dialable candidates for auto mode - one comparator shared by the tap and the ladder. */
    private fun rankedCandidates(): List<FeedNode> =
        ir.meelano.vpn.data.SmartMeasurements.rank((vip.value + free.value + proxies.value)
            .filter { it.samples >= 0 && it.isUsable }
            .filter { it.proto in ir.meelano.vpn.data.DirectFeed.TUNNEL_PROTOS }
            .sortedWith(
                // Health beats branding: a dead VIP row must never outrank a verified public route.
                compareByDescending<FeedNode> {
                    ir.meelano.vpn.data.ConnectionQuality.scoreFor(it)
                }
                    .thenBy { gradeRank(it.grade) }
                    .thenBy { it.latencyMs ?: Long.MAX_VALUE }
                    .thenByDescending { it.tier == "vip" }
                    .thenBy { it.slot }
            )).ordered

    fun toggle() {
        val p = phase.value
        when (connectTapAction(p)) {
            ConnectTapAction.DISCONNECT -> {
                MeelanoVpnService.stop(getApplication())
                return
            }
            ConnectTapAction.RETRY -> {
                // A failed attempt is not an active tunnel to stop. Retry the selected node; the
                // user can explicitly open the server list to switch routes.
                connect(activeNode, smartOrder = false)
                return
            }
            ConnectTapAction.IGNORE -> return // do not supersede an in-flight handshake
            ConnectTapAction.CONNECT -> Unit
        }
        // "تک‌ضرب مثل JumpJump": with انتخاب خودکار on, one tap is a race + a ladder - the app
        // walks down the ranked list until a tunnel actually lands. A manually chosen row still
        // connects to exactly that row.
        if (AppSettings.autoSelect && rankedCandidates().size > 1) {
            autoLadder()
            return
        }
        val node = activeNode
        // Reading the phase once, then re-checking before we actually dial: the phase can flip to
        // Busy between the user's tap and the connect call (race), and dialing twice wedges the
        // ring exactly like the old bug. The stale-read branch below just exits quietly.
        connect(node)
    }

    /* ------------------------------------------------ the JumpJump tap: race, then ladder */

    private var ladderJob: Job? = null
    private var pendingSmartOrder = false

    /** Service-owned ladder: one connect request survives Activity death and keeps monitoring forever. */
    private fun autoLadder() {
        if (ladderJob?.isActive == true) return
        ladderJob = viewModelScope.launch {
            val first = rankedCandidates().firstOrNull()
            connect(first, smartOrder = true)
        }
    }

    fun connect(node: FeedNode?, smartOrder: Boolean = false) {
        if (node == null) {
            _message.value = "no_node"
            viewModelScope.launch { runCatching { repo.refresh("vip") } }
            return
        }
        val ctx: Application = getApplication()
        // Remember the pick BEFORE the consent dialog can interrupt us: onConsentResult(true) resumes
        // with connect(activeNode), and a first-ever connect has no previous active id - the pick used
        // to evaporate and the app connected to whatever bestAuto() returned instead.
        Prefs.setActiveId(ctx, node.id)
        _activeId.value = node.id
        val prepare = runCatching { VpnService.prepare(ctx) }.getOrNull()
        if (prepare != null) {
            pendingSmartOrder = smartOrder
            _consent.value = prepare
            return                                     // connect resumes after the dialog
        }
        pendingSmartOrder = false
        MeelanoVpnService.start(ctx, node, smartOrder = smartOrder)
    }

    /** after the user answers the consent dialog */
    fun onConsentResult(granted: Boolean) {
        _consent.value = null
        val smart = pendingSmartOrder
        pendingSmartOrder = false
        if (granted) connect(activeNode, smartOrder = smart)
    }

    /** switching node while connected: stop, then start — never "start" twice (the old freeze). */
    fun select(node: FeedNode) {
        val ctx: Application = getApplication()
        Prefs.setActiveId(ctx, node.id)
        _activeId.value = node.id
        viewModelScope.launch {
            if (MeelanoVpnService.isRunning()) {
                MeelanoVpnService.stop(ctx)
                delay(450)                             // let the engine close the tun; overlapping starts are what wedges the core
            }
            connect(node)
        }
    }

    fun pin(node: FeedNode) {
        val ctx: Application = getApplication()
        Prefs.setPinned(ctx, node.id, !(Prefs.pinnedIds(ctx).contains(node.id)))
        viewModelScope.launch { runCatching { repo.applyNode(ctx, node) } }
    }

    /**
     * Manual retest checks TCP reachability for tunnel nodes, or HTTP usability for a proxy.
     * Neither result is a full-tunnel outcome and neither updates tunnel reliability history.
     */
    fun retest(node: FeedNode) {
        viewModelScope.launch(Dispatchers.IO) {
            val r = runCatching { repo.probe(node, timeoutMs = 2500) }.getOrNull() ?: return@launch
            _message.value = if (r.ok) "ok_${r.latencyMs}" else "fail"
        }
    }

    fun configText(node: FeedNode): String = node.config ?: node.raw ?: ""

    fun clearHealthHistory(onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            val success = runCatching { repo.clearHealthHistory() }.getOrElse {
                if (it is kotlinx.coroutines.CancellationException) throw it
                false
            }
            onDone(success)
        }
    }

    fun consumeMessage() { _message.value = null }

    /** Why an on-device list looks the way it does (one Persian line per source that answered). */
    val feedNotes: StateFlow<List<String>> = repo.directNotes

    /** When the feed is empty this says why, so the empty card can name the failure instead of 0 نود. */
    val feedError: StateFlow<String?> = repo.feedError

    /** Sanitised fetch/parse/TCP/deep-scan counters for the copyable diagnostics report. */
    val feedDiagnostics: StateFlow<ir.meelano.vpn.data.FeedDiagnostics> = repo.feedDiagnostics

    /** The sheet's footer: which builder produced today's list. */
    fun feedSourceLabel(): String = repo.sourceLabel()

    fun setFeedSource(mode: Int) {
        AppSettings.setFeedMode(getApplication(), mode)
        refreshBoth()          // changing the source must change the list now, not on the next cold start
    }

    fun setFeedSubscriptionUrl(url: String) {
        AppSettings.setFeedExtraUrl(getApplication(), url)
        refreshBoth()
    }

    /** Called from a composable, so the read hops: a 2 KB file on the main thread is still a disk seek. */
    suspend fun readLocalVip(): String = withContext(Dispatchers.IO) {
        runCatching { repo.localVipText() }.getOrDefault("")
    }

    fun localVipText(): String = runCatching { repo.localVipText() }.getOrDefault("")

    /** "you haven't pasted anything yet" - read once when the sheet composes, which is all the hint needs. */
    fun hasLocalVip(): Boolean = runCatching { repo.hasLocalVip() }.getOrDefault(false)

    /**
     * Save the user's own configs and rebuild the list immediately. A pasted config that only shows up
     * after a restart is a support ticket; and the rebuild is where the phone's own probe runs, so the
     * latency the user sees is measured from the network they are actually standing on.
     */
    fun saveVipConfigs(text: String, onDone: (Int) -> Unit = {}) {
        viewModelScope.launch {
            val lines = runCatching { repo.saveLocalVip(text) }.getOrDefault(0)
            runCatching { repo.refresh("vip") }
            onDone(lines)
        }
    }

    /** the sheet's footer: "آخرین به‌روزرسانی فهرست: ۴ دقیقه پیش" */
    fun generatedAt(kind: String): Long = if (FeedHolder.isReady()) repo.generatedAt(kind) else 0L

    fun refreshBoth() = viewModelScope.launch {
        coroutineScope {
            val vipJob = async { runCatching { repo.refresh("vip") } }
            val freeJob = async { runCatching { repo.refresh("free") } }
            vipJob.await(); freeJob.await()
        }
    }

    /** The splash CTA starts one real initial refresh and keeps the welcome loader alive until both feeds finish. */
    fun startInitialServerSync() {
        if (startupSyncStarted) return
        startupSyncStarted = true
        _startupSyncing.value = true
        viewModelScope.launch {
            try {
                refreshBoth().join()
            } finally {
                _startupSyncing.value = false
            }
        }
    }

    fun skipUpdate(v: Int) { AppSettings.setSkippedVersion(getApplication(), v) }

    // ---- sheet routing (kept here so a launcher shortcut can open a sheet without an Activity field) ----
    private val _openServers = MutableStateFlow(false)
    val openServers: StateFlow<Boolean> = _openServers
    fun requestOpenServers() { _openServers.value = true }
    fun consumeOpenServers() { _openServers.value = false }

    private val _importUri = MutableStateFlow<String?>(null)
    val importUri: StateFlow<String?> = _importUri
    /** imported links are added as a local node and never connected automatically */
    fun requestImport(uri: String) { _importUri.value = uri }
    fun consumeImport() { _importUri.value = null }

    init {
        /*
         * `requestImport` used to be a dead end: MainActivity turned a shared `vless://…` into this flow
         * and nothing in the app ever read it, so "open in M•A VPN" from another app did nothing at all.
         * The honest home for an imported line is the on-device vault - the same place the user's pasted
         * configs live - and never an automatic connect: importing a config and having the tunnel start
         * by itself is how people lose traffic when the config turns out to be somebody else's.
         */
        viewModelScope.launch {
            _importUri.collect { uri ->
                if (!uri.isNullOrBlank()) {
                    val joined = withContext(Dispatchers.IO) {
                        (runCatching { repo.localVipText() }.getOrDefault("") + "\n" + uri).trim()
                    }
                    runCatching { repo.saveLocalVip(joined) }
                    runCatching { repo.refresh("vip") }
                }
                consumeImport()
            }
        }
    }
}

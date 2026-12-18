package ir.meelano.vpn.ui

import ir.meelano.vpn.ui.theme.LocalPalette

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.meelano.vpn.BuildConfig
import ir.meelano.vpn.R
import ir.meelano.vpn.data.AppSettings
import ir.meelano.vpn.data.Diagnostics
import ir.meelano.vpn.vpn.ConnectPhase
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay

/**
 * "Send me the report" - the self-test card as one sheet, one tap to copy, one tap to share.
 *
 * Why it lives next to the failure state and not in an "about" page: the only moment a user wants a
 * diagnostic dump is when something broke, and the moment it broke is the moment their memory of the
 * app is being formed. Screenshots of the error toast are useless to whoever operates the fleet; this
 * text is the same size and 40x more useful.
 *
 * Everything privacy-related is decided in [Diagnostics.render] (a flat input that cannot hold a host,
 * plus redaction over free-form fields), so this file has exactly one job: present the string and give
 * it away. The text is selectable on purpose - some people screenshot it, some paste it, and a sheet
 * that only offers a button is a sheet that loses the tail of a long report.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiagnosticsSheet(
    vm: VpnViewModel,
    onDismiss: () -> Unit,
) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val sheetState: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val phase by vm.phase.collectAsState()
    val traffic by vm.traffic.collectAsState()
    val quality by vm.pathQuality.collectAsState()
    val dnaProfiles by ir.meelano.vpn.data.NetworkDna.profiles.collectAsState()
    val dnaNetworkType by vm.networkType.collectAsState()
    val vip by vm.vip.collectAsState()
    val free by vm.free.collectAsState()
    val proxies by vm.proxies.collectAsState()
    val feedError by vm.feedError.collectAsState()
    val feedNotes by vm.feedNotes.collectAsState()
    val feedDiagnostics by vm.feedDiagnostics.collectAsState()
    val localHistory by vm.localConnectionHistory.collectAsState()
    val historyNodes = (vip + free + proxies).associateBy { it.id.lowercase(Locale.ROOT) }
    var showHistory by remember { mutableStateOf(false) }
    var confirmHistoryClear by remember { mutableStateOf(false) }
    var historyNotice by remember { mutableStateOf("") }
    var historyNow by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000)
            historyNow = System.currentTimeMillis()
        }
    }
    val visibleHistory = localHistory.filter {
        historyNow >= it.atMs && historyNow - it.atMs <= 7L * 24 * 60 * 60 * 1000
    }
    val usableCount = vip.size + free.size + proxies.count { it.isUsable }

    val node = vm.activeNode ?: vm.bestAuto()
    val error = (phase as? ConnectPhase.Failed)?.reason ?: ""
    val report = remember(error, traffic, node, usableCount, feedError, feedNotes, feedDiagnostics,
        AppSettings.lastBlockReport, AppSettings.regime, AppSettings.mtu, AppSettings.dnsProvider) {
        Diagnostics.render(
            Diagnostics.Input(
                versionName = BuildConfig.VERSION_NAME,
                versionCode = BuildConfig.VERSION_CODE,
                buildId = BuildConfig.BUILD_ID,
                channel = BuildConfig.CHANNEL,
                coreLinked = BuildConfig.CORE_LINKED,
                coreEngine = BuildConfig.CORE_ENGINE,
                regime = AppSettings.regime,
                detectedRegime = AppSettings.detectedRegime,
                mtu = AppSettings.mtu,
                fragmentAuto = AppSettings.fragmentAuto,
                muxEnabled = AppSettings.muxEnabled,
                killSwitch = AppSettings.killSwitch,
                dnsProvider = AppSettings.dnsProvider,
                nodeLabel = node?.name ?: "",
                nodeGrade = node?.grade ?: "",
                nodeLatencyMs = node?.latencyMs ?: -1L,
                connectedSeconds = traffic.seconds,
                rxBytes = traffic.rx,
                txBytes = traffic.tx,
                error = error,
                blockReport = AppSettings.lastBlockReport,
                feedCount = usableCount,
                feedSource = vm.feedSourceLabel(),
                feedStages = feedDiagnostics.stages(),
                feedRoutes = feedDiagnostics.routes(),
                feedError = feedError.orEmpty(),
                feedNotes = feedNotes.take(8).joinToString(" | "),
                coreBridge = ir.meelano.vpn.vpn.XrayBridge.describe(),
            )
        )
    }
    var done by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = p.surface,
        contentColor = p.text,
        dragHandle = null,
        modifier = Modifier.fillMaxHeight(.96f),
    ) {
        Column(Modifier.fillMaxSize()) {
            Box(
                Modifier
                    .padding(top = 10.dp)
                    .size(width = 32.dp, height = 3.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(p.tint(0.18f))
                    .align(Alignment.CenterHorizontally)
            )
            Row(
                Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(if (showHistory) R.string.history_title else R.string.diag_title),
                    fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = p.text,
                    modifier = Modifier.weight(1f),
                )
                MeelanoButton(
                    label = stringResource(if (showHistory) R.string.history_back_to_diagnostics else R.string.history_open),
                    onClick = { showHistory = !showHistory },
                    tone = BtnTone.Tonal,
                    size = BtnSize.Small,
                )
            }

            if (showHistory) {
                Column(Modifier.fillMaxWidth().weight(1f)
                    .verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 10.dp)) {
                    Text(stringResource(if (AppSettings.feedback) R.string.history_local_only else R.string.history_paused),
                        color = p.muted, fontSize = 11.sp, lineHeight = 16.sp)
                    Spacer(Modifier.height(10.dp))
                    if (visibleHistory.isEmpty()) {
                        Text(stringResource(R.string.history_empty), color = p.faint, fontSize = 12.sp,
                            modifier = Modifier.padding(vertical = 22.dp))
                    } else {
                        visibleHistory.asReversed().forEach { event ->
                            val nodeName = historyNodes[event.nodeId]?.name?.takeIf { it.isNotBlank() }
                                ?: ctx.getString(R.string.history_unknown_node)
                            val time = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                                .format(Date(event.atMs))
                            val title = if (event.success) R.string.history_success else R.string.history_failure
                            val detail = buildString {
                                append(faIso(time))
                                event.latencyMs?.let { append(" · ").append(faIso("${it}ms")) }
                            }
                            Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)
                                .clip(RoundedCornerShape(14.dp)).background(p.well).padding(12.dp)) {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Text(stringResource(title), color = if (event.success) p.accent else p.danger,
                                        fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                    Text(faIso(nodeName), color = p.text, fontSize = 11.sp, maxLines = 1)
                                }
                                Text(detail, color = p.muted, fontSize = 10.sp, modifier = Modifier.padding(top = 3.dp))
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    MeelanoButton(
                        label = stringResource(R.string.health_clear),
                        onClick = { confirmHistoryClear = true; historyNotice = "" },
                        tone = BtnTone.Ghost,
                        size = BtnSize.Small,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (historyNotice.isNotBlank()) {
                        Text(historyNotice, color = p.muted, fontSize = 11.sp, modifier = Modifier.padding(top = 8.dp))
                    }
                }
            } else {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            val advisorState = when (phase) {
                is ConnectPhase.Connected -> ir.meelano.vpn.data.LocalAdvisor.State.CONNECTED
                is ConnectPhase.Failed -> ir.meelano.vpn.data.LocalAdvisor.State.FAILED
                is ConnectPhase.Idle -> ir.meelano.vpn.data.LocalAdvisor.State.IDLE
                else -> ir.meelano.vpn.data.LocalAdvisor.State.CONNECTING
            }
            Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp)
                .heightIn(max = 180.dp).verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.advisor_title), color = p.text,
                    fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Text(stringResource(R.string.advisor_local), color = p.muted, fontSize = 11.sp)
                val dna = dnaProfiles[ir.meelano.vpn.data.NetworkDna.kind(dnaNetworkType)]?.takeIf {
                    val now = android.os.SystemClock.elapsedRealtime()
                    now >= it.observedAtMs && now - it.observedAtMs <= ir.meelano.vpn.data.NetworkDna.MAX_AGE_MS
                }
                Text(stringResource(R.string.dna_title), color = p.text, fontSize = 13.sp)
                Text(stringResource(R.string.dna_privacy), color = p.muted, fontSize = 11.sp, lineHeight = 16.sp)
                val kindLabel = when (ir.meelano.vpn.data.NetworkDna.kind(dnaNetworkType)) {
                    ir.meelano.vpn.data.NetworkDna.Kind.WIFI -> R.string.dna_wifi
                    ir.meelano.vpn.data.NetworkDna.Kind.MOBILE -> R.string.dna_mobile
                    ir.meelano.vpn.data.NetworkDna.Kind.ETHERNET -> R.string.dna_ethernet
                    null -> R.string.dna_unknown
                }
                Text("نوع شبکه: ${stringResource(kindLabel)}", color = p.muted, fontSize = 11.sp)
                val dnaLabel = when (dna?.condition) {
                    ir.meelano.vpn.data.NetworkDna.Condition.LEARNING -> R.string.dna_learning
                    ir.meelano.vpn.data.NetworkDna.Condition.RESPONDING -> R.string.dna_responding
                    ir.meelano.vpn.data.NetworkDna.Condition.DEGRADED -> R.string.dna_degraded
                    null -> R.string.dna_unknown
                }
                Text(stringResource(dnaLabel), color = p.muted, fontSize = 11.sp)
                dna?.let {
                    val latency = it.medianMs?.let { ms -> " · میانه: ${faIso("${ms}ms")}" }.orEmpty()
                    Text("نمونه: ${faIso(it.rounds.toString())} · ناموفق اخیر: ${faIso(it.failures.toString())}$latency",
                        color = p.muted, fontSize = 11.sp)
                }

                Text(stringResource(R.string.serverless_quality_description), color = p.muted,
                    fontSize = 11.sp, lineHeight = 16.sp)
                ir.meelano.vpn.data.LocalAdvisor.assess(advisorState, usableCount,
                    quality.rounds, quality.failedRounds).forEach { advice ->
                    val message = when (advice) {
                        ir.meelano.vpn.data.LocalAdvisor.Advice.NO_SERVERS -> R.string.advisor_no_servers
                        ir.meelano.vpn.data.LocalAdvisor.Advice.WAIT_FOR_CONNECTION -> R.string.advisor_wait
                        ir.meelano.vpn.data.LocalAdvisor.Advice.CONNECTION_FAILED -> R.string.advisor_failed
                        ir.meelano.vpn.data.LocalAdvisor.Advice.NO_CHECKS -> R.string.advisor_no_checks
                        ir.meelano.vpn.data.LocalAdvisor.Advice.CHECKS_DEGRADED -> R.string.advisor_degraded
                        ir.meelano.vpn.data.LocalAdvisor.Advice.HTTPS_RESPONDING -> R.string.advisor_responding
                        ir.meelano.vpn.data.LocalAdvisor.Advice.DNS_UNVERIFIED -> R.string.advisor_dns
                    }
                    Text("• " + stringResource(message), color = p.muted,
                        fontSize = 11.sp, lineHeight = 16.sp)
                }
            }

            SelectionContainer(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 10.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(p.well)
                    .padding(13.dp)
                    .heightIn(max = 340.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    report,
                    fontSize = 11.5.sp, lineHeight = 18.sp, color = p.text,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                )
            }

            Row(
                Modifier.fillMaxWidth().padding(horizontal = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                MeelanoButton(
                    label = stringResource(R.string.diag_copy),
                    onClick = {
                        runCatching {
                            val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("meelano-diagnostics", report))
                            done = ctx.getString(R.string.diag_copied)
                        }
                    },
                    tone = BtnTone.Tonal,
                    size = BtnSize.Small,
                    modifier = Modifier.weight(1f),
                )
                MeelanoButton(
                    label = stringResource(R.string.diag_share),
                    onClick = {
                        runCatching {
                            val send = Intent(Intent.ACTION_SEND)
                                .setType("text/plain")
                                .putExtra(Intent.EXTRA_TEXT, report)
                            ctx.startActivity(Intent.createChooser(send, ctx.getString(R.string.diag_title)))
                        }.onFailure { done = ctx.getString(R.string.diag_no_share) }
                    },
                    tone = BtnTone.Ghost,
                    size = BtnSize.Small,
                    modifier = Modifier.weight(1f),
                )
            }

            Spacer(Modifier.height(6.dp))
            Text(
                done.ifBlank { stringResource(R.string.diag_note) },
                fontSize = 10.5.sp, lineHeight = 15.sp, color = p.faint,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 4.dp),
            )
            Spacer(Modifier.height(18.dp))
            }
            }
        }
    }
    if (confirmHistoryClear) {
        AlertDialog(
            onDismissRequest = { confirmHistoryClear = false },
            title = { Text(stringResource(R.string.health_clear_confirm)) },
            text = { Text(stringResource(R.string.health_clear_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmHistoryClear = false
                    vm.clearHealthHistory { success ->
                        historyNotice = ctx.getString(if (success) R.string.health_clear_done else R.string.health_clear_error)
                    }
                }) { Text(stringResource(R.string.health_clear_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmHistoryClear = false }) {
                    Text(stringResource(R.string.health_clear_cancel))
                }
            },
        )
    }
}

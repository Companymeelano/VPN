package ir.meelano.vpn.ui

import ir.meelano.vpn.ui.theme.LocalMotionPrefs
import ir.meelano.vpn.ui.theme.LocalPalette
import ir.meelano.vpn.ui.theme.Motion

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.meelano.vpn.R
import ir.meelano.vpn.data.AppSettings
import ir.meelano.vpn.data.FeedNode
import ir.meelano.vpn.update.UpdateManager
import ir.meelano.vpn.vpn.ConnectPhase
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.width

/**
 * The only screen. Why it is stacked like this (full reasoning in docs/DESIGN-SYSTEM.md):
 *
 *   [ ambient glow + control core ]   the whole upper half is ONE object: the thing you tap
 *   [ node chip ]                     what you are going through — one line, always visible
 *   [ banner slot ]                   update / notice: never a dialog that blocks the launch
 *   [ bottom row ]                    secondary actions, thumb height
 *
 * Nothing scrolls. A VPN home screen that scrolls is a VPN home screen with too much on it.
 * The glow, the ring and the status colour are the same three signals read at three distances:
 * from across the room you see the halo, at arm's length the ring, close up the words.
 */
@Composable
fun HomeScreen(vm: VpnViewModel) {
    val p = LocalPalette.current
    val phase by vm.phase.collectAsState()
    val traffic by vm.traffic.collectAsState()
    val pathQuality by vm.pathQuality.collectAsState()
    val networkType by vm.networkType.collectAsState()
    val trace by vm.trace.collectAsState()
    val vip by vm.vip.collectAsState()
    val free by vm.free.collectAsState()
    val proxies by vm.proxies.collectAsState()
    val activeId by vm.activeId.collectAsState()
    val syncing by vm.syncing.collectAsState()
    val update by vm.updateState.collectAsState()
    val openServersFlag by vm.openServers.collectAsState()

    val ctx = LocalContext.current
    var servers by remember { mutableStateOf(false) }
    var settings by remember { mutableStateOf(false) }
    var diagnostics by remember { mutableStateOf(false) }
    var radar by remember { mutableStateOf(false) }
    var qualityDetails by remember { mutableStateOf(false) }
    var showUpdate by remember { mutableStateOf(false) }
    var onboard by remember { mutableStateOf(!AppSettings.onboardingDone) }

    LaunchedEffect(openServersFlag) {
        if (openServersFlag) {
            servers = true
            vm.consumeOpenServers()
        }
    }

    // Traffic is published every second; do not concatenate and re-rank the entire public feed on
    // each speed tick. These derived values only need recalculation when feeds, selection, or proof
    // quality actually changes.
    val allNodes = remember(vip, free, proxies) { vip + free + proxies }
    val node = remember(allNodes, activeId, pathQuality) {
        allNodes.firstOrNull { it.id == activeId && it.isUsable } ?: vm.bestAuto()
    }
    val connected = phase is ConnectPhase.Connected
    val busy = phase !is ConnectPhase.Idle && phase !is ConnectPhase.Connected && phase !is ConnectPhase.Failed
    val available = (update as? UpdateManager.State.Available)?.info
    val bannerVisible = available != null && available.versionCode != AppSettings.skippedVersion

    Scaffold(contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0)) { _ ->
        // The luxury treatment is material depth, not ornament: a vertical fall from the surface tone
        // into the well tone (lamp-above lighting), then the ambient glow as the only light source.
        // A flat single colour is what read as "سفید ساده" in the daylight theme the user sent back.
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(p.bg, if (p.isDark) p.well else p.surfaceHigh),
                    ),
                ),
        ) {
            // The halo cross-fades between state colours instead of hard-switching (2.8.1): a lamp
            // that snaps from blue to red reads as a glitch; a lamp that *becomes* red reads as a
            // room. Both parameters animate together so colour and intensity never desync.
            val glowAccent by animateColorAsState(
                targetValue = when {
                    phase is ConnectPhase.Failed -> p.danger
                    connected -> p.accent
                    busy -> p.info
                    else -> p.accent
                },
                animationSpec = tween<Color>(Motion.breathMs / 2),
                label = "glowAccent",
            )
            val glowIntensity by animateFloatAsState(
                targetValue = when {
                    connected -> if (p.isDark) 0.20f else 0.11f
                    busy -> if (p.isDark) 0.13f else 0.07f
                    else -> if (p.isDark) 0.07f else 0.045f
                },
                animationSpec = tween<Float>(Motion.breathMs / 2),
                label = "glowIntensity",
            )
            AmbientGlow(accent = glowAccent, intensity = glowIntensity)

            Column(
                Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                TopBar(
                    connected = connected,
                    syncing = syncing,
                    onRefresh = { vm.refreshBoth() },
                    onSettings = { settings = true },
                )

                SmartConnectPanel(
                    quality = pathQuality,
                    networkType = networkType,
                    onOpenRadar = { radar = true },
                    onOpenQuality = { qualityDetails = true },
                    phase = phase,
                    traffic = traffic,
                    node = node,
                    onToggle = { vm.toggle() },
                    onOpenSheet = { servers = true },
                )

                /*
                 * Throughput, drawn. Under the ring on purpose: the ring answers "am I connected", this
                 * answers "and how is it going", and the second question is the one that makes people
                 * uninstall. Only when there is something to say, so the first run stays a clean circle.
                 */
                if (connected || trace.totalSamples > 0) {
                    SpeedChart(
                        trace = trace,
                        live = connected,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    )
                }

                /*
                 * The moment of truth. A failed connect is the one screen where a user decides whether
                 * this app is worth keeping, and "خطا occurred" tells them nothing. One line of
                 * diagnosis + one button that changes a real setting (AdviceCard.kt) — fetched from the
                 * server, which sees the whole fleet, never invented locally.
                 */
                /*
                 * The shareable report, and only under a failure. That is the one moment it is worth
                 * anything: it turns «اتصال برقرار نشد» into twelve lines someone else can act on, without
                 * a screenshot of a toast and without the user having to describe what they pressed.
                 */
                if (phase is ConnectPhase.Failed) {
                    MeelanoButton(
                        label = stringResource(R.string.diag_open),
                        onClick = { diagnostics = true },
                        tone = BtnTone.Ghost,
                        size = BtnSize.Small,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
                    )
                }

                (phase as? ConnectPhase.Failed)?.let { f ->
                    AdviceCard(
                        err = f.reason,
                        proto = node?.proto ?: "",
                        tier = node?.tier ?: "free",
                        onSwitchNode = { servers = true },
                        onRetry = { vm.toggle() },
                    )
                }

                Spacer(Modifier.height(8.dp))
                // a caret, not an icon: this control *opens* the list, it does not do anything
                if (node == null) {
                    // "لیست ویژه به اپ نرسید" was a whole sentence sitting where a control belongs -
                    // and it duplicated the servers sheet it pointed at. Now it's one mint-dotted pill:
                    // the message AND the action, in the element's own size.
                    Row(
                        Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(
                                Brush.verticalGradient(listOf(p.tint(0.10f), p.tint(0.04f))),
                            )
                            .border(1.dp, p.accent.copy(alpha = 0.28f), RoundedCornerShape(999.dp))
                            .clickable { servers = true }
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(p.accent),
                        )
                        Spacer(Modifier.size(8.dp))
                        Text(
                            stringResource(R.string.home_no_nodes_notice),
                            color = p.text, fontSize = 12.sp, fontWeight = FontWeight.Medium,
                        )
                    }
                } else {
                    MeelanoButton(
                        label = if (AppSettings.autoSelect && activeId == null) {
                            stringResource(R.string.seg_auto)
                        } else {
                            node.countryFa().ifEmpty { node.name }
                        },
                        onClick = { servers = true },
                        tone = BtnTone.Tonal,
                        size = BtnSize.Small,
                        iconRes = if (connected) R.drawable.ic_shield else R.drawable.ic_location,
                        trailingChevron = true,
                    )
                }

                Spacer(Modifier.weight(1f))

                AnimatedVisibility(
                    visible = bannerVisible && available != null,
                    enter = fadeIn() + expandVertically(tween(200)),
                    exit = fadeOut() + shrinkVertically(tween(150)),
                ) {
                    UpdateBanner(
                        version = available?.versionName ?: "",
                        size = humanSize(available?.sizeBytes ?: 0),
                        onOpen = { showUpdate = true },
                        onSkip = { available?.let { AppSettings.setSkippedVersion(ctx, it.versionCode) } },
                    )
                }

                BottomRow(
                    nodes = vip.size + free.size + proxies.count { it.isUsable },
                    syncing = syncing,
                    onServers = { servers = true },
                    onSettings = { settings = true },
                )
                // the same studio signature as on onboarding: homes and doors carry the same mark
                BrandFooter()
                Spacer(Modifier.height(6.dp))
            }
        }
    }

    if (servers) {
        ServerListSheet(
            vm = vm,
            vip = vip,
            free = free,
            proxies = proxies,
            activeId = activeId,
            syncing = syncing,
            onDismiss = { servers = false },
        )
    }
    if (settings) SettingsSheet(vm = vm, onDismiss = { settings = false })
    if (diagnostics) DiagnosticsSheet(vm = vm, onDismiss = { diagnostics = false })
    if (qualityDetails) ConnectionInsightsSheet(
        quality = pathQuality,
        networkType = networkType,
        onDismiss = { qualityDetails = false },
        onOpenDiagnostics = { qualityDetails = false; diagnostics = true },
    )
    if (radar) AuroraRadarSheet(
        nodes = (vip + free + proxies).distinctBy { it.id },
        phase = phase,
        path = pathQuality,
        networkType = networkType,
        activeId = activeId,
        onDismiss = { radar = false },
        onServers = { radar = false; servers = true },
    )
    if (showUpdate) UpdateSheet(vm, onDismiss = { showUpdate = false })
    if (onboard) OnboardingScreen(onDone = { AppSettings.setOnboardingDone(ctx); onboard = false })
}

/** the mark, the name, and a live state light — the app is readable from the top bar alone */
@Composable
private fun TopBar(connected: Boolean, syncing: Boolean, onRefresh: () -> Unit, onSettings: () -> Unit) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BrandGlyph(
            BrandGlyphKind.Shield,
            Modifier.size(22.dp),
            color = p.accent,
            contentDescription = stringResource(R.string.app_short),
        )
        Spacer(Modifier.size(8.dp))
        Text(
            stringResource(R.string.app_short),
            color = p.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.1.sp,
        )
        Spacer(Modifier.weight(1f))
        // Theme, one tap away instead of buried three panels deep: a cycle, not a menu — the icon
        // IS the state (follow-system / dark / light), so the control doubles as its own legend.
        val themeIcon = when (AppSettings.themeMode) {
            AppSettings.THEME_DARK -> R.drawable.ic_moon
            AppSettings.THEME_LIGHT -> R.drawable.ic_sun
            else -> R.drawable.ic_theme_auto
        }
        MeelanoIconButton(
            iconRes = themeIcon,
            contentDescription = stringResource(R.string.set_theme),
            onClick = {
                val next = when (AppSettings.themeMode) {
                    AppSettings.THEME_SYSTEM -> AppSettings.THEME_DARK
                    AppSettings.THEME_DARK -> AppSettings.THEME_LIGHT
                    else -> AppSettings.THEME_SYSTEM
                }
                AppSettings.setThemeMode(ctx, next)
            },
            sizeDp = 38.dp,
            corner = 12.dp,
            tintIn = if (AppSettings.themeMode == AppSettings.THEME_SYSTEM) p.muted else p.accent,
        )
        Spacer(Modifier.width(6.dp))
        // the light and the words are the same signal at two sizes: readable from across the room,
        // and legible at arm's length, without opening anything
        StateDot(
            on = connected,
            label = if (connected) stringResource(R.string.st_connected) else stringResource(R.string.st_idle),
        )
        Spacer(Modifier.width(6.dp))
        MeelanoIconButton(
            iconRes = R.drawable.ic_refresh,
            contentDescription = stringResource(R.string.refresh),
            onClick = onRefresh,
            sizeDp = 38.dp,
            corner = 12.dp,
            enabled = !syncing,
            tintIn = if (syncing) p.accent else p.muted,
        )
        Spacer(Modifier.width(6.dp))
        MeelanoIconButton(
            iconRes = R.drawable.ic_settings,
            contentDescription = stringResource(R.string.settings),
            onClick = onSettings,
            sizeDp = 38.dp,
            corner = 12.dp,
        )
    }
}

// (NodeChip became MeelanoButton with a caret: the old pill had no press state at all, so on a phone
// it was indistinguishable from a label — which is exactly why people tapped it and nothing happened.)

@Composable
private fun BottomRow(nodes: Int, syncing: Boolean, onServers: () -> Unit, onSettings: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MeelanoButton(
            label = if (syncing) "…" else toFa(stringResource(R.string.set_server_count, nodes)),
            onClick = onServers,
            tone = BtnTone.Tonal,
            size = BtnSize.Small,
            iconRes = R.drawable.ic_server,
            loading = syncing,
        )
        MeelanoButton(
            label = stringResource(R.string.settings),
            onClick = onSettings,
            tone = BtnTone.Ghost,
            size = BtnSize.Small,
            iconRes = R.drawable.ic_settings,
        )
    }
}

/**
 * One ambient light source. A drawn radial gradient, not a bitmap halo: it follows the state colour,
 * costs 0 bytes of APK, and cannot seam on a 2.75" phone or a 7" tablet. Static when reduced motion
 * is on — the colour still carries the state, only the breathing stops.
 */
@Composable
private fun AmbientGlow(accent: Color, intensity: Float) {
    // LocalMotionPrefs, not AppSettings directly: the theme folds the system-wide animation scale into
    // the same object, and this is the heaviest loop in the app - a full-screen radial gradient behind
    // the whole home screen, re-rendered every frame for 2.4s at a time, for as long as the app is open.
    val t = if (LocalMotionPrefs.current.loopsAllowed()) rememberInfiniteTransition(label = "glow") else null
    val pulse = t?.animateFloat(
        0.72f, 1f,
        infiniteRepeatable(tween(Motion.breathMs, easing = LinearEasing), RepeatMode.Reverse),
        label = "pulse",
    )
    val k = pulse?.value ?: 1f
    Canvas(Modifier.fillMaxSize()) {
        drawRect(
            Brush.radialGradient(
                colors = listOf(accent.copy(alpha = intensity * k), Color.Transparent),
                center = Offset(size.width / 2f, size.height * 0.32f),
                radius = size.minDimension * 0.95f,
            )
        )
    }
}

/**
 * The «نسخه‌ی جدید آمد» slab on the home screen: the same raised-lit body as the rest of the kit,
 * now with the breathing accent halo — the one moment on this screen allowed to be loud.
 */
@Composable
private fun UpdateBanner(version: String, size: String, onOpen: () -> Unit, onSkip: () -> Unit) {
    val p = LocalPalette.current
    val reduced = AppSettings.reducedMotion
    val breath = androidx.compose.animation.core.rememberInfiniteTransition(label = "updBanner")
    val glow by breath.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            androidx.compose.animation.core.tween(if (reduced) 0 else 1500),
            androidx.compose.animation.core.RepeatMode.Reverse,
        ),
        label = "updBannerGlow",
    )
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 2.dp)
            .drawBehind {
                // `size` is shadowed here by the banner's `size: String` parameter — the DrawScope
                // dimension must be reached through the receiver explicitly.
                drawRect(
                    brush = androidx.compose.ui.graphics.Brush.radialGradient(
                        0f to p.accent.copy(alpha = 0.22f * glow),
                        1f to Color.Transparent,
                        center = androidx.compose.ui.geometry.Offset(this.size.width / 2f, this.size.height / 2f),
                        radius = maxOf(this.size.width, this.size.height) * 0.8f,
                    ),
                )
            }
            .meeExtruded(
                corner = 14.dp,
                depth = 3.5.dp,
                wallTop = p.on(p.accent, 0.55f),
                wallBottom = p.shade(0.5f),
                shadowAlpha = 0.7f,
            )
            .clip(RoundedCornerShape(14.dp))
            .background(
                androidx.compose.ui.graphics.Brush.verticalGradient(
                    listOf(p.accent.copy(alpha = 0.18f), p.accent.copy(alpha = 0.07f)),
                ),
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(8.dp).clip(RoundedCornerShape(4.dp)).background(p.accent))
        Spacer(Modifier.size(10.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.upd_title), color = p.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text(faIso("v$version · $size"), color = p.muted, fontSize = 11.sp)
        }
        Column(horizontalAlignment = Alignment.End) {
            MeelanoButton(
                label = stringResource(R.string.upd_now),
                onClick = onOpen,
                tone = BtnTone.Primary,
                size = BtnSize.Small,
                iconRes = R.drawable.ic_download,
            )
            Spacer(Modifier.height(3.dp))
            MeelanoButton(
                label = stringResource(R.string.upd_skipping),
                onClick = onSkip,
                tone = BtnTone.Ghost,
                size = BtnSize.Small,
            )
        }
    }
}

internal fun humanSize(bytes: Long): String {
    val s = when {
        bytes <= 0 -> return "—"
        bytes < 1024 -> "$bytes B"
        bytes < 1048576 -> String.format("%.0f KB", bytes / 1024.0)
        else -> String.format("%.1f MB", bytes / 1048576.0)
    }
    return faIso(s) // «۱۲٫۱ MB» — Persian digits, Latin unit kept and isolated
}

/** connect-stage percentage; the Persian percent sign, because this sits inside Persian copy */
internal fun pct(v: Float): String = toFa((v.coerceIn(0f, 1f) * 100).roundToInt()) + "٪"

/** the feed ships only a 2-letter code; the app owns the Persian country names (never the vendor's) */
internal fun FeedNode.countryFa(): String = cc?.trim()?.uppercase()?.let { CcFa.of(it) } ?: "—"

private object CcFa {
    private val m = mapOf(
        "DE" to "آلمان", "NL" to "هلند", "FR" to "فرانسه", "GB" to "انگلستان", "UK" to "انگلستان",
        "SE" to "سوئد", "FI" to "فنلاند", "NO" to "نروژ", "DK" to "دانمارک", "IS" to "ایسلند",
        "US" to "آمریکا", "CA" to "کانادا", "MX" to "مکزیک", "TR" to "ترکیه", "AE" to "امارات",
        "AT" to "اتریش", "CH" to "سوئیس", "BE" to "بلژیک", "IT" to "ایتالیا", "ES" to "اسپانیا",
        "PT" to "پرتغال", "GR" to "یونان", "CZ" to "چک", "PL" to "لهستان", "HU" to "مجارستان",
        "RO" to "رومانی", "BG" to "بلغارستان", "RS" to "صربستان", "HR" to "کرواسی", "SI" to "اسلوونی",
        "IE" to "ایرلند", "LU" to "لوکزامبورگ", "LV" to "لتونی", "LT" to "لیتوانی", "EE" to "استونی",
        "UA" to "اوکراین", "RU" to "روسیه", "BY" to "بلاروس", "MD" to "مولداوی", "IN" to "هند",
        "PK" to "پاکستان", "SG" to "سنگاپور", "MY" to "مالزی", "ID" to "اندونزی", "TH" to "تایلند",
        "VN" to "ویتنام", "PH" to "فیلیپین", "JP" to "ژاپن", "KR" to "کره جنوبی", "HK" to "هنگ‌کنگ",
        "TW" to "تایوان", "CN" to "چین", "AU" to "استرالیا", "NZ" to "نیوزیلند", "BR" to "برزیل",
        "AR" to "آرژانتین", "CL" to "شیلی", "CO" to "کلمبیا", "PE" to "پرو", "ZA" to "آفریقای جنوبی",
        "EG" to "مصر", "MA" to "مراکش", "TN" to "تونس", "DZ" to "الجزایر", "LY" to "لیبی",
        "KE" to "کنیا", "NG" to "نیجریه", "GH" to "غنا", "ET" to "اتیوپی",
        "KZ" to "قزاقستان", "UZ" to "ازبکستان", "TM" to "ترکمنستان", "KG" to "قرقیزستان", "TJ" to "تاجیکستان",
        "AM" to "ارمنستان", "GE" to "گرجستان", "AZ" to "آذربایجان", "IQ" to "عراق", "IR" to "ایران",
        "QA" to "قطر", "OM" to "عمان", "BH" to "بحرین", "KW" to "کویت", "JO" to "اردن", "LB" to "لبنان",
        "SY" to "سوریه", "IL" to "فلسطین اشغالی", "SA" to "عربستان", "YE" to "یمن", "CY" to "قبرس",
        "MT" to "مالت", "SK" to "اسلواکی", "AL" to "آلبانی", "BA" to "بوسنی", "MK" to "مقدونیه",
    )
    fun of(cc: String): String = m[cc] ?: cc
}

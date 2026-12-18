package ir.meelano.vpn.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.delay
import ir.meelano.vpn.R
import ir.meelano.vpn.data.AppSettings
import ir.meelano.vpn.data.FeedNode
import ir.meelano.vpn.data.NodeHealthLedger
import ir.meelano.vpn.ui.theme.LocalMotionPrefs
import ir.meelano.vpn.ui.theme.LocalPalette
import ir.meelano.vpn.vpn.ConnectPhase
import ir.meelano.vpn.vpn.PathQuality
import kotlin.math.cos
import kotlin.math.sin

/** Aurora is a local observatory: it never implies GPS, geographic topology, or unmeasured reachability. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AuroraRadarSheet(
    nodes: List<FeedNode>,
    phase: ConnectPhase,
    path: PathQuality,
    networkType: String,
    activeId: String?,
    onDismiss: () -> Unit,
    onServers: () -> Unit,
) {
    val p = LocalPalette.current
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val dna by ir.meelano.vpn.data.NetworkDna.profiles.collectAsState()
    val kind = ir.meelano.vpn.data.NetworkDna.kind(networkType)
    var elapsedNow by remember { mutableLongStateOf(android.os.SystemClock.elapsedRealtime()) }
    var wallNow by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(15_000)
            elapsedNow = android.os.SystemClock.elapsedRealtime()
            wallNow = System.currentTimeMillis()
        }
    }
    val profile = dna[kind]?.takeIf { elapsedNow >= it.observedAtMs && elapsedNow - it.observedAtMs <= ir.meelano.vpn.data.NetworkDna.MAX_AGE_MS }
    val active = phase is ConnectPhase.Connected
    val fresh = nodes.filter {
        it.tunnelObservedAtMs > 0 && NodeHealthLedger.isFresh(it.tunnelObservedAtMs, wallNow)
    }
    val usable = nodes.count { it.isUsable }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheet,
        containerColor = p.bg,
        contentColor = p.text,
        dragHandle = null,
        modifier = Modifier.fillMaxHeight(.96f),
    ) {
        Column(
            Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(p.surface, p.bg)))
                .verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
        ) {
            Row(Modifier.fillMaxWidth().padding(top = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(42.dp).clip(RoundedCornerShape(14.dp))
                    .background(Brush.linearGradient(listOf(p.accent.copy(alpha = .30f), p.accent.copy(alpha = .08f))))
                    .border(1.dp, p.accent.copy(alpha = .35f), RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
                    Text("✦", color = p.accent, fontSize = 22.sp)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("AURORA · رادار شبکه", color = p.text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text("نمای زنده از شواهد همین دستگاه", color = p.muted, fontSize = 11.sp)
                }
                MeelanoIconButton(R.drawable.ic_close, "بستن رادار", onDismiss, sizeDp = 40.dp, corner = 13.dp)
            }
            Spacer(Modifier.height(14.dp))
            RadarOrb(
                active = active,
                degraded = profile?.condition == ir.meelano.vpn.data.NetworkDna.Condition.DEGRADED ||
                    (path.rounds >= 3 && path.failedRounds >= 2),
                points = usable.coerceAtMost(16),
                modifier = Modifier.fillMaxWidth().height(230.dp),
            )
            Text("طرح رادار شماتیک است؛ موقعیت جغرافیایی یا مسیر دقیق سرورها نمایش داده نمی‌شود.",
                color = p.muted, fontSize = 11.sp, lineHeight = 17.sp, modifier = Modifier.padding(top = 6.dp))
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                MetricTile("مسیرهای آماده", faIso(usable.toString()), p.accent, Modifier.weight(1f))
                MetricTile("شواهد تازه", faIso(fresh.size.toString()), p.info, Modifier.weight(1f))
                MetricTile("بررسی HTTPS", faIso(path.rounds.toString()), p.warn, Modifier.weight(1f))
            }
            Spacer(Modifier.height(17.dp))
            Text("وضعیت شبکه", color = p.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            val transport = when (kind) {
                ir.meelano.vpn.data.NetworkDna.Kind.WIFI -> stringResource(R.string.dna_wifi)
                ir.meelano.vpn.data.NetworkDna.Kind.MOBILE -> stringResource(R.string.dna_mobile)
                ir.meelano.vpn.data.NetworkDna.Kind.ETHERNET -> stringResource(R.string.dna_ethernet)
                null -> stringResource(R.string.dna_unknown)
            }
            val stateText = when {
                active && profile?.condition == ir.meelano.vpn.data.NetworkDna.Condition.DEGRADED -> "اتصال برقرار؛ نشانهٔ افت در نمونه‌های اخیر"
                active -> "تونل برقرار · $transport"
                phase is ConnectPhase.Failed -> "آخرین تلاش ناموفق؛ علت شبکه از این نما قطعی نیست"
                else -> "آمادهٔ بررسی · $transport"
            }
            InfoCard(stateText, profile?.medianMs?.let { "میانهٔ بررسی محلی: ${faIso("${it}ms")}" }
                ?: "هنوز اندازه‌گیری تازهٔ کافی نداریم.")
            Spacer(Modifier.height(18.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("مسیرهای دیده‌شده", color = p.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text("فقط سابقهٔ محلیِ تازه", color = p.faint, fontSize = 10.sp)
            }
            Spacer(Modifier.height(8.dp))
            val ranked = nodes.sortedWith(compareByDescending<FeedNode> { it.id == activeId }
                .thenByDescending { it.tunnelObservedAtMs }
                .thenBy { it.slot }).take(8)
            if (ranked.isEmpty()) {
                InfoCard("هنوز مسیری در فید نیست", "همگام‌سازی سرورها را انجام دهید تا گزینه‌های موجود نمایش داده شوند.")
            } else ranked.forEach { node ->
                val observed = node.tunnelObservedAtMs > 0 && NodeHealthLedger.isFresh(node.tunnelObservedAtMs, wallNow)
                val selected = node.id == activeId && active
                val detail = when {
                    selected -> "مسیر فعلی"
                    observed -> "${node.tunnelSamples} نمونهٔ تونل · ${node.tunnelLatencyMs?.let { faIso("${it}ms") } ?: "بدون RTT"}"
                    node.isUsable -> "در فید موجود؛ هنوز در این دستگاه آزمون نشده"
                    else -> "آماده نیست"
                }
                RouteRow(node.name.ifBlank { node.countryFa().ifBlank { node.proto.uppercase() } }, detail,
                    selected, observed, onClick = onServers)
            }
            Spacer(Modifier.height(10.dp))
            MeelanoButton(
                label = "مشاهدهٔ همهٔ سرورها",
                onClick = onServers,
                tone = BtnTone.Tonal,
                size = BtnSize.Small,
                iconRes = R.drawable.ic_server,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(18.dp))
            Text("حریم خصوصی", color = p.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text("رادار از دادهٔ موقعیت مکانی استفاده نمی‌کند. «مسیر آماده» از اطلاعات فید است و به معنی پاسخ‌گویی قطعی نیست؛ فقط نمونه‌های آزمون تونل همین دستگاه به‌عنوان شواهد محلی شمرده می‌شوند. اطلاعات رادار به سرور ارسال نمی‌شود.",
                color = p.muted, fontSize = 11.sp, lineHeight = 17.sp, modifier = Modifier.padding(top = 5.dp))
            Spacer(Modifier.height(26.dp))
        }
    }
}

@Composable
private fun RadarOrb(active: Boolean, degraded: Boolean, points: Int, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    val loopsAllowed = LocalMotionPrefs.current.loopsAllowed()
    val angle = if (!loopsAllowed) 0f else {
        val transition = rememberInfiniteTransition(label = "auroraRadar")
        val sweep by transition.animateFloat(0f, 360f,
            infiniteRepeatable(tween(8000, easing = LinearEasing), RepeatMode.Restart), label = "radarSweep")
        sweep
    }
    val ring = if (degraded) p.danger else p.accent
    Box(modifier.semantics {
        contentDescription = if (degraded) "رادار شماتیک؛ نشانهٔ افت در بررسی‌های محلی"
            else if (active) "رادار شماتیک؛ تونل فعال، $points نشانگر مسیر"
            else "رادار شماتیک محلی، $points نشانگر؛ بدون موقعیت جغرافیایی"
    }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val radius = size.minDimension * .43f
            drawCircle(ring.copy(alpha = .08f), radius, Offset(cx, cy))
            for (fraction in listOf(.38f, .68f, 1f))
                drawCircle(ring.copy(alpha = if (fraction == 1f) .48f else .19f), radius * fraction, Offset(cx, cy), style = Stroke(1.dp.toPx()))
            drawLine(ring.copy(alpha = .18f), Offset(cx - radius, cy), Offset(cx + radius, cy), 1.dp.toPx())
            drawLine(ring.copy(alpha = .18f), Offset(cx, cy - radius), Offset(cx, cy + radius), 1.dp.toPx())
            val sweep = Math.toRadians(angle.toDouble())
            val endX = cx + radius * cos(sweep).toFloat()
            val endY = cy + radius * sin(sweep).toFloat()
            drawLine(Brush.linearGradient(listOf(ring.copy(alpha = .03f), ring.copy(alpha = if (active) .75f else .45f)), start = Offset(cx, cy), end = Offset(endX, endY)), Offset(cx, cy), Offset(endX, endY), 2.dp.toPx())
            val count = points.coerceIn(0, 16)
            repeat(count) { i ->
                val a = Math.toRadians((i * 137.5 - 90).toDouble())
                val r = radius * (.36 + ((i * 37) % 61) / 100.0).toFloat()
                val x = cx + r * cos(a).toFloat()
                val y = cy + r * sin(a).toFloat()
                drawCircle(if (i == 0 && active) p.info else ring, if (i == 0 && active) 4.dp.toPx() else 2.6.dp.toPx(), Offset(x, y))
            }
            drawCircle(p.surface, 19.dp.toPx(), Offset(cx, cy))
            drawCircle(ring.copy(alpha = .7f), 19.dp.toPx(), Offset(cx, cy), style = Stroke(1.dp.toPx()))
            drawCircle(ring, 4.dp.toPx(), Offset(cx, cy))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(if (degraded) "توجه" else if (active) "تونل" else "رادار", color = p.text, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            Text(if (active) "فعال" else "محلی", color = p.muted, fontSize = 9.sp)
        }
    }
}

@Composable
private fun MetricTile(label: String, value: String, accent: Color, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    Column(modifier.clip(RoundedCornerShape(18.dp)).background(p.surfaceHigh.copy(alpha = .72f))
        .border(1.dp, p.line, RoundedCornerShape(18.dp)).padding(horizontal = 11.dp, vertical = 12.dp)) {
        Text(value, color = accent, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text(label, color = p.muted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun InfoCard(title: String, body: String) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(p.surfaceHigh.copy(alpha = .6f))
        .border(1.dp, p.line, RoundedCornerShape(18.dp)).padding(14.dp)) {
        Text(title, color = p.text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        Text(body, color = p.muted, fontSize = 11.sp, lineHeight = 16.sp)
    }
}

@Composable
private fun RouteRow(title: String, detail: String, selected: Boolean, observed: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(15.dp))
        .background(if (selected) p.accent.copy(alpha = .12f) else p.surfaceHigh.copy(alpha = .42f))
        .border(1.dp, if (selected) p.accent.copy(alpha = .45f) else p.line, RoundedCornerShape(15.dp))
        .clickable(onClick = onClick).padding(horizontal = 13.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(if (selected) p.accent else if (observed) p.info else p.faint))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = p.text, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(detail, color = p.muted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(if (selected) "اکنون" else if (observed) "تازه" else "فید", color = if (selected) p.accent else p.faint, fontSize = 10.sp)
    }
}

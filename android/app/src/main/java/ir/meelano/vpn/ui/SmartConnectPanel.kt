package ir.meelano.vpn.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.meelano.vpn.R
import ir.meelano.vpn.data.FeedNode
import ir.meelano.vpn.ui.theme.LocalPalette
import ir.meelano.vpn.vpn.ConnectPhase
import ir.meelano.vpn.vpn.Traffic
import ir.meelano.vpn.vpn.PathQuality

/** Screenshot-inspired home control; the buttons remain text-labelled and keyboard accessible. */
@Composable
fun SmartConnectPanel(quality: PathQuality, networkType: String, onOpenRadar: () -> Unit, onOpenQuality: () -> Unit, phase: ConnectPhase, traffic: Traffic, node: FeedNode?, onToggle: () -> Unit, onOpenSheet: () -> Unit) {
    val p = LocalPalette.current
    val connected = phase is ConnectPhase.Connected
    val busy = phase !is ConnectPhase.Idle && phase !is ConnectPhase.Connected && phase !is ConnectPhase.Failed
    val shape = RoundedCornerShape(28.dp)
    val background = if (p.isDark) listOf(Color(0xFF103A6B), Color(0xFF072345), p.bg)
        else listOf(p.surfaceHigh, p.surface, p.bg)
    val buttonColors = if (p.isDark) listOf(Color(0xFF2585E8), Color(0xFF0754A6))
        else listOf(p.accent, p.accentDeep)
    val buttonText = if (p.isDark) Color.White else p.accentInk
    val status = when { connected -> "متصل"; busy -> "در حال اتصال"; phase is ConnectPhase.Failed -> "اتصال ناموفق"; else -> "آماده اتصال" }
    val seconds = if (connected) traffic.seconds.coerceAtLeast(0) else 0
    val clock = faIso("%02d:%02d:%02d".format(java.util.Locale.ROOT, seconds / 3600, (seconds / 60) % 60, seconds % 60))
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp)
            .clip(shape).background(Brush.verticalGradient(background))
            .border(1.dp, p.line, shape).padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("AURORA", color = p.accent, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                Text("MILAD VPN · SECURE NETWORK", color = p.muted, fontSize = 8.sp, letterSpacing = 1.sp, maxLines = 1)
            }
            Row(Modifier.clip(RoundedCornerShape(50)).background(p.accent.copy(alpha = .10f))
                .border(1.dp, p.accent.copy(alpha = .30f), RoundedCornerShape(50))
                .clickable(onClickLabel = stringResource(R.string.radar_open), onClick = onOpenRadar)
                .padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                BrandGlyph(BrandGlyphKind.Radar, Modifier.size(18.dp), color = p.accent)
                Spacer(Modifier.size(5.dp))
                Text("رادار", color = p.accent, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        Spacer(Modifier.height(7.dp))
        val network = when (networkType) {
            "wifi" -> stringResource(R.string.network_wifi)
            "mobile" -> stringResource(R.string.network_mobile)
            "ethernet" -> stringResource(R.string.network_ethernet)
            else -> stringResource(R.string.network_unknown)
        }
        Text(if (connected || busy) "$status · $network" else status,
            color = if (phase is ConnectPhase.Failed) p.danger else p.text, fontSize = 13.sp)
        Text(clock, color = p.text, fontSize = 30.sp, fontWeight = FontWeight.Light, maxLines = 1)
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("↓ " + if (connected) humanRate(traffic.rxPerSec) else "—", color = p.muted, fontSize = 11.sp)
            Text("↑ " + if (connected) humanRate(traffic.txPerSec) else "—", color = p.muted, fontSize = 11.sp)
        }
        if (connected && quality.rounds > 0) {
            val variability = quality.variationMs?.let { faIso("${it}ms") } ?: "—"
            val failure = quality.failurePercent?.let { toFa(it) + "٪" } ?: "—"
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(50))
                    .clickable(
                        role = Role.Button,
                        onClickLabel = stringResource(R.string.quality_details),
                        onClick = onOpenQuality,
                    )
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text("نوسان Cloudflare: $variability · دور ناموفق: $failure",
                    color = p.muted, fontSize = 10.sp, maxLines = 1, modifier = Modifier.weight(1f))
                Text("جزئیات ›", color = p.accent, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        Spacer(Modifier.height(9.dp))
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(p.well.copy(alpha = .55f))
            .clickable(onClickLabel = "انتخاب سرور", onClick = onOpenSheet).padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BrandGlyph(BrandGlyphKind.Location, Modifier.size(22.dp), color = p.accent)
            Text(node?.name ?: "انتخاب خودکار سرور", color = p.text, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text("‹", color = p.muted, fontSize = 18.sp)
        }
        Spacer(Modifier.height(10.dp))
        Box(Modifier.shadow(12.dp, CircleShape).clip(RoundedCornerShape(40.dp))
            .background(Brush.verticalGradient(buttonColors))
            .clickable(onClickLabel = if (connected) "قطع اتصال" else "اتصال", onClick = onToggle)
            .padding(horizontal = 34.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                BrandGlyph(BrandGlyphKind.Shield, Modifier.size(32.dp), color = buttonText)
                Text(if (connected) "قطع اتصال" else if (busy) "در حال اتصال" else "اتصال هوشمند", color = buttonText, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

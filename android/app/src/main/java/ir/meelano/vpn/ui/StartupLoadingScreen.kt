package ir.meelano.vpn.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.meelano.vpn.R
import ir.meelano.vpn.data.SyncProgress
import ir.meelano.vpn.ui.theme.LocalMotionPrefs
import ir.meelano.vpn.ui.theme.LocalPalette

/** Brand-matched indeterminate loader with a truthful, data-backed progress rail. */
@Composable
fun StartupLoadingScreen(progress: SyncProgress) {
    val p = LocalPalette.current
    val reduced = LocalMotionPrefs.current.reduced
    val infinite = rememberInfiniteTransition(label = "startupGlow")
    val glow by if (reduced) remember { androidx.compose.runtime.mutableFloatStateOf(0.12f) }
    else infinite.animateFloat(
        initialValue = 0.09f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(tween(1800), RepeatMode.Reverse),
        label = "glow",
    )
    val stage = when (progress.stage) {
        SyncProgress.Stage.FETCH -> stringResource(R.string.startup_stage_fetch)
        SyncProgress.Stage.PARSE -> stringResource(R.string.startup_stage_parse)
        SyncProgress.Stage.PROBE -> stringResource(R.string.startup_stage_probe)
        SyncProgress.Stage.SCAN -> stringResource(R.string.startup_stage_scan)
        SyncProgress.Stage.RANK -> stringResource(R.string.startup_stage_rank)
        SyncProgress.Stage.IDLE -> stringResource(R.string.startup_stage_prepare)
    }

    Box(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(p.surfaceHigh, p.bg, p.well)),
        ),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 30.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(Modifier.size(204.dp), contentAlignment = Alignment.Center) {
                Box(
                    Modifier.size(194.dp).alpha(glow)
                        .shadow(28.dp, CircleShape, ambientColor = p.accent, spotColor = p.accent)
                        .background(p.accent, CircleShape),
                )
                Box(
                    Modifier.size(178.dp).clip(CircleShape)
                        .background(Brush.verticalGradient(listOf(p.surfaceHigh, p.bezelBottom)))
                        .border(1.dp, p.accent.copy(alpha = 0.30f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        painter = painterResource(R.drawable.ic_launcher_field),
                        contentDescription = stringResource(R.string.app_name),
                        modifier = Modifier.size(132.dp),
                        contentScale = ContentScale.Fit,
                    )
                }
                CircularProgressIndicator(
                    modifier = Modifier.size(202.dp),
                    color = p.accent,
                    trackColor = p.line.copy(alpha = 0.48f),
                    strokeWidth = 2.5.dp,
                    strokeCap = StrokeCap.Round,
                )
            }
            Spacer(Modifier.height(34.dp))
            Text(
                stringResource(R.string.startup_title),
                color = p.text,
                fontSize = 21.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.startup_subtitle),
                color = p.muted,
                fontSize = 13.sp,
                lineHeight = 20.sp,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(24.dp))
            Text(stage, color = p.accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(10.dp))
            val fraction = progress.overallFraction
            Canvas(
                Modifier.fillMaxWidth().height(5.dp)
                    .clip(RoundedCornerShape(50)).background(p.line.copy(alpha = 0.30f)),
            ) {
                if (fraction > 0f) {
                    drawRoundRect(
                        color = p.accent,
                        size = androidx.compose.ui.geometry.Size(size.width * fraction, size.height),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            val status = if (progress.active) toFa(progress.percentText)
            else stringResource(R.string.startup_preparing)
            Text(status, color = p.faint, fontSize = 11.sp, textAlign = TextAlign.Center)
        }
    }
}

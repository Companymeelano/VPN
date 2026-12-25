package ir.meelano.vpn.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.meelano.vpn.R
import ir.meelano.vpn.ui.theme.LocalMotionPrefs
import ir.meelano.vpn.ui.theme.LocalPalette
import kotlinx.coroutines.delay

/** A brief, skippable brand introduction with a readable creator credit. */
@Composable
fun LaunchScreen(onDone: () -> Unit) {
    val p = LocalPalette.current
    val reduced = LocalMotionPrefs.current.reduced
    val opacity = remember(reduced) { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(reduced) {
        if (!reduced) opacity.animateTo(1f, tween(350))
        // Give the author credit enough time to be read, without trapping the user on a splash.
        delay(if (reduced) 2_000L else 3_250L)
        onDone()
    }
    BackHandler { onDone() }
    BoxWithConstraints(
        Modifier.fillMaxSize()
            .background(Brush.verticalGradient(listOf(p.surfaceHigh, p.bg, p.well)))
            .padding(horizontal = 24.dp, vertical = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        val compact = maxHeight < 460.dp
        Column(
            modifier = Modifier.fillMaxWidth().alpha(opacity.value),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val shape = RoundedCornerShape(28.dp)
            Box(
                Modifier.size(if (compact) 76.dp else 108.dp)
                    .shadow(20.dp, shape, ambientColor = p.accent, spotColor = p.accent)
                    .clip(shape)
                    .background(Brush.verticalGradient(listOf(p.surfaceHigh, p.bezelBottom)))
                    .border(1.dp, p.line, shape),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_launcher_field),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit,
                )
            }
            Spacer(Modifier.height(if (compact) 12.dp else 24.dp))
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Text("MILAD VPN", color = p.text, fontSize = if (compact) 25.sp else 32.sp,
                    fontWeight = FontWeight.Bold, letterSpacing = 1.sp, textAlign = TextAlign.Center)
            }
            Spacer(Modifier.height(if (compact) 10.dp else 18.dp))
            val creditShape = RoundedCornerShape(20.dp)
            Row(
                modifier = Modifier.fillMaxWidth(0.94f)
                    .shadow(12.dp, creditShape, ambientColor = p.accent.copy(alpha = 0.24f))
                    .clip(creditShape)
                    .background(Brush.horizontalGradient(listOf(p.surfaceHigh, p.well)))
                    .border(1.dp, p.accent.copy(alpha = 0.48f), creditShape)
                    .padding(horizontal = 18.dp, vertical = if (compact) 12.dp else 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Box(
                    Modifier.size(if (compact) 42.dp else 50.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(p.accent.copy(alpha = 0.14f))
                        .border(1.dp, p.accent.copy(alpha = 0.35f), RoundedCornerShape(16.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("M", color = p.accent, fontSize = if (compact) 22.sp else 26.sp,
                        fontWeight = FontWeight.Black)
                }
                Spacer(Modifier.size(14.dp))
                Column(horizontalAlignment = Alignment.Start) {
                    Text(stringResource(R.string.splash_creator), color = p.muted,
                        fontSize = if (compact) 12.sp else 13.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(3.dp))
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Text("Milad Yaghoobi", color = p.text,
                            fontSize = if (compact) 17.sp else 20.sp,
                            fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
            }
            Spacer(Modifier.height(if (compact) 12.dp else 20.dp))
            MeelanoButton(
                label = stringResource(R.string.splash_skip),
                onClick = onDone,
                modifier = Modifier.fillMaxWidth(0.94f),
                size = BtnSize.Medium,
                tone = BtnTone.Primary,
                fill = true,
            )
        }
    }
}

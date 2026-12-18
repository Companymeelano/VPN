package ir.meelano.vpn.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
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

/** A short, skippable brand introduction. It never controls the VPN service lifecycle. */
@Composable
fun LaunchScreen(onDone: () -> Unit) {
    val p = LocalPalette.current
    val reduced = LocalMotionPrefs.current.reduced
    val opacity = remember(reduced) { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(reduced) {
        if (!reduced) opacity.animateTo(1f, tween(350))
        delay(if (reduced) 300L else 850L)
        onDone()
    }
    BackHandler { onDone() }
    BoxWithConstraints(
        Modifier.fillMaxSize()
            .background(Brush.verticalGradient(listOf(p.surfaceHigh, p.bg, p.well)))
            .clickable(onClickLabel = stringResource(R.string.splash_skip), onClick = onDone)
            .padding(horizontal = 24.dp, vertical = 20.dp),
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
            Spacer(Modifier.height(if (compact) 8.dp else 18.dp))
            Text(stringResource(R.string.splash_creator), color = p.muted, fontSize = 13.sp,
                textAlign = TextAlign.Center)
            Spacer(Modifier.height(4.dp))
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Text("Milad Yaghoobi", color = p.accent, fontSize = if (compact) 17.sp else 20.sp,
                    fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = 1)
            }
        }
    }
}

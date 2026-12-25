package ir.meelano.vpn.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.meelano.vpn.R
import ir.meelano.vpn.ui.theme.LocalPalette
import ir.meelano.vpn.vpn.PathQuality

/** A transparent view of the exact HTTPS health observations shown on the home card. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConnectionInsightsSheet(
    quality: PathQuality,
    networkType: String,
    onDismiss: () -> Unit,
    onOpenDiagnostics: () -> Unit,
) {
    val p = LocalPalette.current
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val network = when (networkType) {
        "wifi" -> stringResource(R.string.network_wifi)
        "mobile" -> stringResource(R.string.network_mobile)
        "ethernet" -> stringResource(R.string.network_ethernet)
        else -> stringResource(R.string.network_unknown)
    }
    val latency = quality.latencyMs?.let { faIso("${it} ms") } ?: "—"
    val variation = quality.variationMs?.let { faIso("${it} ms") } ?: "—"
    val failure = quality.failurePercent?.let { toFa(it) + "٪" } ?: "—"

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheet,
        containerColor = p.surface,
        contentColor = p.text,
        dragHandle = null,
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 28.dp),
        ) {
            Text(stringResource(R.string.quality_sheet_title), color = p.text,
                fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text(stringResource(R.string.quality_sheet_intro), color = p.muted,
                fontSize = 13.sp, lineHeight = 19.sp)
            Spacer(Modifier.height(18.dp))

            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
                    .background(Brush.verticalGradient(listOf(p.surfaceHigh, p.well)))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(13.dp),
            ) {
                Metric(stringResource(R.string.quality_network), network)
                Metric(stringResource(R.string.quality_rounds), toFa(quality.rounds))
                Metric(stringResource(R.string.quality_latest_cf), latency)
                Metric(stringResource(R.string.quality_variation_cf), variation)
                Metric(stringResource(R.string.quality_failed_rounds), failure)
            }

            Spacer(Modifier.height(14.dp))
            Text(stringResource(R.string.quality_window_note), color = p.muted,
                fontSize = 12.sp, lineHeight = 18.sp)
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.quality_limits_note), color = p.faint,
                fontSize = 11.sp, lineHeight = 17.sp)
            Spacer(Modifier.height(16.dp))
            MeelanoButton(
                label = stringResource(R.string.diag_open),
                onClick = onOpenDiagnostics,
                modifier = Modifier.fillMaxWidth(),
                tone = BtnTone.Tonal,
                size = BtnSize.Medium,
            )
        }
    }
}

@Composable
private fun Metric(label: String, value: String) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = p.muted, fontSize = 12.sp)
        Text(value, color = p.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

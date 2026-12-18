package ir.meelano.vpn.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import ir.meelano.vpn.R
import ir.meelano.vpn.ui.theme.LocalPalette

/** Purpose-built, theme-aware metal-and-cyan glyphs. Larger hero uses get a bevel; tiny controls keep
 * the same silhouette but stay crisp. All geometry is vector-drawn, so it scales without bitmap blur. */
enum class BrandGlyphKind { Shield, Server, Radar, Speed, Settings, Location, Download, Upload, Refresh, Bolt, Support }

private fun brandGlyphForResource(id: Int): BrandGlyphKind? = when (id) {
    R.drawable.ic_shield, R.drawable.ic_launcher_monochrome -> BrandGlyphKind.Shield
    R.drawable.ic_server -> BrandGlyphKind.Server
    R.drawable.ic_radar -> BrandGlyphKind.Radar
    R.drawable.ic_speed -> BrandGlyphKind.Speed
    R.drawable.ic_settings -> BrandGlyphKind.Settings
    R.drawable.ic_location -> BrandGlyphKind.Location
    R.drawable.ic_download -> BrandGlyphKind.Download
    R.drawable.ic_upload -> BrandGlyphKind.Upload
    R.drawable.ic_refresh -> BrandGlyphKind.Refresh
    R.drawable.ic_bolt -> BrandGlyphKind.Bolt
    else -> null
}

@Composable
fun BrandGlyph(
    kind: BrandGlyphKind,
    modifier: Modifier = Modifier,
    color: Color = LocalPalette.current.accent,
    contentDescription: String? = null,
) {
    val p = LocalPalette.current
    val silver = if (p.isDark) Color(0xFFE8F4FF) else Color(0xFF31536D)
    val edge = if (p.isDark) Color(0xFF83A8C7) else Color(0xFF7A9BB4)
    val shadow = if (p.isDark) Color(0xFF00101D) else Color(0xFF8AA4BA)
    val semanticsModifier = if (contentDescription == null) modifier else modifier.semantics { this.contentDescription = contentDescription }
    Canvas(semanticsModifier) {
        val unit = size.minDimension / 100f
        val ink = Brush.linearGradient(listOf(silver, color, edge), Offset(14f * unit, 5f * unit), Offset(83f * unit, 96f * unit))
        scale(unit, unit, pivot = Offset.Zero) {
            // a subtle cast shadow and upper bevel make even a small glyph feel machined, not flat
            drawGlyph(kind, ink, color, shadow.copy(alpha = if (p.isDark) .48f else .24f), silver, edge)
        }
    }
}

@Composable
fun AppSectionGlyph(resourceId: Int, modifier: Modifier = Modifier, tint: Color = LocalPalette.current.accent, contentDescription: String? = null) {
    val kind = brandGlyphForResource(resourceId)
    if (kind == null) {
        androidx.compose.material3.Icon(
            painter = androidx.compose.ui.res.painterResource(resourceId), contentDescription = contentDescription,
            modifier = modifier, tint = tint,
        )
    } else {
        BrandGlyph(kind, modifier, color = tint, contentDescription = contentDescription)
    }
}

private fun DrawScope.drawGlyph(kind: BrandGlyphKind, metal: Brush, accent: Color, shadow: Color, silver: Color, edge: Color) {
    val stroke = Stroke(width = 6f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    fun path(build: Path.() -> Unit) = Path().apply(build)
    fun line(points: List<Offset>, brush: Brush = metal, width: Float = 5f) {
        for (i in 0 until points.lastIndex) drawLine(brush, points[i], points[i + 1], width, cap = StrokeCap.Round)
    }
    fun shieldPath(dx: Float = 0f, dy: Float = 0f) = path {
        moveTo(50f + dx, 9f + dy); lineTo(83f + dx, 21f + dy); lineTo(80f + dx, 53f + dy)
        cubicTo(78f + dx, 71f + dy, 65f + dx, 85f + dy, 50f + dx, 93f + dy)
        cubicTo(35f + dx, 85f + dy, 22f + dx, 71f + dy, 20f + dx, 53f + dy)
        lineTo(17f + dx, 21f + dy); close()
    }
    when (kind) {
        BrandGlyphKind.Shield -> {
            drawPath(shieldPath(0f, 3f), shadow)
            drawPath(shieldPath(), Brush.linearGradient(listOf(edge, accent, silver), Offset(18f, 10f), Offset(82f, 92f)))
            drawPath(shieldPath(), metal, style = Stroke(4.2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            // keyhole lock motif
            drawArc(metal, 215f, 110f, false, Offset(36f, 34f), Size(28f, 31f), style = Stroke(5f, cap = StrokeCap.Round))
            drawRoundRect(Brush.verticalGradient(listOf(silver, accent)), Offset(30f, 51f), Size(40f, 30f), androidx.compose.ui.geometry.CornerRadius(7f))
            drawCircle(shadow, 3.2f, Offset(50f, 62f)); drawLine(shadow, Offset(50f, 63f), Offset(50f, 72f), 4f, cap = StrokeCap.Round)
            drawLine(Brush.linearGradient(listOf(silver, edge)), Offset(25f, 25f), Offset(35f, 20f), 2.4f, cap = StrokeCap.Round)
        }
        BrandGlyphKind.Server -> {
            listOf(Offset(16f, 18f), Offset(16f, 46f), Offset(16f, 74f)).forEachIndexed { index, o ->
                drawRoundRect(shadow, Offset(o.x + 1f, o.y + 2f), Size(68f, 20f), androidx.compose.ui.geometry.CornerRadius(6f))
                drawRoundRect(Brush.verticalGradient(listOf(silver, if (index == 0) accent.copy(alpha = .8f) else edge)), o, Size(68f, 20f), androidx.compose.ui.geometry.CornerRadius(6f))
                drawRoundRect(metal, o, Size(68f, 20f), androidx.compose.ui.geometry.CornerRadius(6f), style = Stroke(2.5f))
                drawCircle(if (index == 0) accent else edge, 3.4f, Offset(25f, o.y + 10f))
                drawLine(shadow, Offset(37f, o.y + 10f), Offset(72f, o.y + 10f), 2.5f, cap = StrokeCap.Round)
            }
        }
        BrandGlyphKind.Radar -> {
            drawCircle(shadow, 38f, Offset(51f, 53f), style = Stroke(7f))
            drawCircle(metal, 38f, Offset(50f, 50f), style = Stroke(5f))
            drawCircle(edge, 23f, Offset(50f, 50f), style = Stroke(2.6f))
            drawLine(metal, Offset(50f, 13f), Offset(50f, 87f), 2.5f)
            drawLine(metal, Offset(13f, 50f), Offset(87f, 50f), 2.5f)
            val sweep = path { moveTo(50f, 50f); lineTo(50f, 13f); cubicTo(70f, 16f, 84f, 31f, 87f, 50f); close() }
            drawPath(sweep, Brush.linearGradient(listOf(accent.copy(alpha = .65f), accent.copy(alpha = .03f))))
            drawLine(Brush.linearGradient(listOf(silver, accent)), Offset(50f, 50f), Offset(79f, 28f), 4.5f)
            drawCircle(silver, 5f, Offset(70f, 34f)); drawCircle(accent, 2.5f, Offset(70f, 34f))
        }
        BrandGlyphKind.Speed -> {
            drawArc(shadow, 190f, 160f, false, Offset(13f, 15f), Size(74f, 72f), style = Stroke(9f, cap = StrokeCap.Round))
            drawArc(metal, 190f, 160f, false, Offset(13f, 12f), Size(74f, 72f), style = Stroke(7f, cap = StrokeCap.Round))
            drawArc(Brush.linearGradient(listOf(accent, silver)), 195f, 130f, false, Offset(18f, 17f), Size(64f, 62f), style = Stroke(3f, cap = StrokeCap.Round))
            line(listOf(Offset(23f, 66f), Offset(28f, 62f)), Brush.linearGradient(listOf(edge, silver)), 3f)
            line(listOf(Offset(31f, 38f), Offset(35f, 41f)), Brush.linearGradient(listOf(edge, silver)), 3f)
            line(listOf(Offset(50f, 26f), Offset(50f, 32f)), Brush.linearGradient(listOf(edge, silver)), 3f)
            line(listOf(Offset(69f, 38f), Offset(65f, 41f)), Brush.linearGradient(listOf(edge, silver)), 3f)
            drawLine(shadow, Offset(51f, 59f), Offset(70f, 37f), 6f, cap = StrokeCap.Round)
            drawLine(Brush.linearGradient(listOf(silver, accent)), Offset(50f, 56f), Offset(69f, 35f), 4f, cap = StrokeCap.Round)
            drawCircle(accent, 8f, Offset(50f, 57f)); drawCircle(silver, 3f, Offset(47f, 54f))
        }
        BrandGlyphKind.Settings -> {
            drawCircle(shadow, 30f, Offset(51f, 53f), style = Stroke(11f))
            drawCircle(metal, 30f, Offset(50f, 50f), style = Stroke(10f))
            for (a in 0..7) rotate(a * 45f, Offset(50f, 50f)) {
                drawRoundRect(Brush.verticalGradient(listOf(silver, edge)), Offset(44f, 7f), Size(12f, 20f), androidx.compose.ui.geometry.CornerRadius(3f))
            }
            drawCircle(Brush.radialGradient(listOf(silver, accent, edge)), 15f, Offset(50f, 50f))
            drawCircle(shadow, 7f, Offset(50f, 50f)); drawCircle(metal, 5f, Offset(48f, 48f))
        }
        BrandGlyphKind.Location -> {
            val pin = path {
                moveTo(50f, 92f); cubicTo(43f, 79f, 21f, 58f, 21f, 40f); cubicTo(21f, 19f, 34f, 9f, 50f, 9f)
                cubicTo(66f, 9f, 79f, 19f, 79f, 40f); cubicTo(79f, 58f, 57f, 79f, 50f, 92f); close()
            }
            drawPath(pin, shadow); drawPath(pin, Brush.linearGradient(listOf(silver, accent, edge)))
            drawPath(pin, metal, style = Stroke(3f))
            drawCircle(shadow, 14f, Offset(51f, 42f)); drawCircle(Brush.radialGradient(listOf(accent, edge)), 12f, Offset(50f, 39f))
            drawCircle(silver, 4f, Offset(46f, 35f))
        }
        BrandGlyphKind.Download, BrandGlyphKind.Upload -> {
            val up = kind == BrandGlyphKind.Upload
            drawRoundRect(shadow, Offset(18f, if (up) 42f else 69f), Size(64f, 18f), androidx.compose.ui.geometry.CornerRadius(6f))
            drawRoundRect(Brush.verticalGradient(listOf(accent, edge)), Offset(18f, if (up) 38f else 65f), Size(64f, 18f), androidx.compose.ui.geometry.CornerRadius(6f))
            drawPath(path {
                if (!up) { moveTo(50f, 10f); lineTo(50f, 56f); moveTo(30f, 39f); lineTo(50f, 59f); lineTo(70f, 39f) }
                else { moveTo(50f, 61f); lineTo(50f, 15f); moveTo(30f, 33f); lineTo(50f, 13f); lineTo(70f, 33f) }
            }, metal, style = Stroke(8f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawLine(shadow, Offset(51f, if (up) 57f else 11f), Offset(51f, if (up) 13f else 57f), 2f)
        }
        BrandGlyphKind.Refresh -> {
            drawArc(shadow, 205f, 270f, false, Offset(15f, 18f), Size(72f, 68f), style = Stroke(9f, cap = StrokeCap.Round))
            drawArc(metal, 205f, 270f, false, Offset(12f, 14f), Size(72f, 68f), style = Stroke(7f, cap = StrokeCap.Round))
            drawPath(path { moveTo(18f, 28f); lineTo(16f, 12f); lineTo(32f, 15f) }, Brush.linearGradient(listOf(silver, accent)), style = Stroke(6f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawPath(path { moveTo(82f, 72f); lineTo(84f, 88f); lineTo(68f, 85f) }, Brush.linearGradient(listOf(silver, accent)), style = Stroke(6f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawCircle(accent.copy(alpha = .22f), 9f, Offset(48f, 49f)); drawCircle(metal, 4f, Offset(47f, 47f))
        }
        BrandGlyphKind.Bolt -> {
            val bolt = path { moveTo(57f, 7f); lineTo(23f, 54f); lineTo(45f, 54f); lineTo(39f, 92f); lineTo(77f, 39f); lineTo(55f, 39f); close() }
            drawPath(bolt, shadow, style = Stroke(8f, cap = StrokeCap.Round, join = StrokeJoin.Round)); drawPath(bolt, Brush.linearGradient(listOf(silver, accent, edge)))
            drawPath(bolt, metal, style = Stroke(3f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        BrandGlyphKind.Support -> {
            val bubble = path { moveTo(18f, 18f); cubicTo(18f, 12f, 23f, 10f, 30f, 10f); lineTo(70f, 10f); cubicTo(78f, 10f, 82f, 15f, 82f, 22f); lineTo(82f, 58f); cubicTo(82f, 65f, 77f, 69f, 70f, 69f); lineTo(44f, 69f); lineTo(27f, 88f); lineTo(29f, 68f); cubicTo(22f, 67f, 18f, 63f, 18f, 56f); close() }
            drawPath(bubble, shadow, style = Stroke(7f, cap = StrokeCap.Round)); drawPath(bubble, Brush.linearGradient(listOf(silver, edge, accent)))
            drawPath(bubble, metal, style = Stroke(3f))
            listOf(Offset(36f, 40f), Offset(50f, 40f), Offset(64f, 40f)).forEach { drawCircle(shadow, 4f, Offset(it.x + 1f, it.y + 1f)); drawCircle(accent, 3f, it) }
        }
    }
}

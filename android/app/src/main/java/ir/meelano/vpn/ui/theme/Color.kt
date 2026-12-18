package ir.meelano.vpn.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * The single colour source for BOTH themes, and the only place a colour is ever written down.
 * `design/preview/index.html` carries the same values as CSS custom properties under
 * `:root` (dark) and `body.light` (light), and `res/values(-night)/colors.xml` carries them for the
 * parts Android paints (window background before the first frame, notification, QS tile, launcher
 * field). Three mirrors, one truth: the CI job `check-theme.sh` fails if they disagree.
 *
 * Rules this palette enforces:
 *  - ONE accent in the whole product; status colours are semantic, never decorative;
 *  - never pure black (OLED smearing + harsh at night), never pure-white text on white;
 *  - every text/interactive pair is >= 4.5:1, icons/glyphs >= 3:1 - in BOTH themes
 *    (checked, see docs/DESIGN-SYSTEM.md §14);
 *  - **no screen may hardcode a colour.** The old code read the dark object directly, which made the
 *    light theme half-work: M3 surfaces flipped, everything painted from `Meelano.*` stayed dark.
 *    Screens read `LocalPalette.current` instead, so a theme change is a recomposition, not a bug.
 *
 * Dark surfaces are lit from above (top edge lighter than bottom). Light surfaces are lit the same
 * way but the *medium* inverts: a raised face is white with a grey underside and a dark hairline,
 * a well is grey with a light inner top edge. Hence `raised*`/`bezel*` are palette roles, not
 * constants, and highlights go through `tint()` (white in dark, black in light) - a 6% white film is
 * invisible on white paper, which is what broke the buttons.
 */
@Immutable
data class Palette(
    val isDark: Boolean,
    // surfaces
    val bg: Color,
    val surface: Color,
    val surfaceHigh: Color,
    val line: Color,
    val hairline: Color,
    val well: Color,
    val bezelTop: Color,
    val bezelBottom: Color,
    // text
    val text: Color,
    val muted: Color,
    val faint: Color,
    // semantic
    val accent: Color,
    val accentDeep: Color,
    val accentInk: Color,
    val info: Color,
    val warn: Color,
    val danger: Color,
    // control-kit roles (see Controls.kt)
    val raisedTop: Color,
    val raisedBottom: Color,
    val dangerTop: Color,
    val dangerBottom: Color,
    val dangerInk: Color,
    /** Grade A uses the theme accent role, checked for contrast in both appearance modes. */
    val gradeA: Color,
) {
    fun grade(grade: String): Color = when (grade) {
        "A" -> gradeA
        "B" -> info
        "C" -> warn
        else -> danger
    }

    /** The highlight film: white in dark, black in light. Never use Color.White directly. */
    fun tint(alpha: Float): Color =
        (if (isDark) Color.White else Color.Black).copy(alpha = alpha)

    /** Shadows and ink hairlines. Light theme needs softer ones - black on white is heavy. */
    fun shade(alpha: Float): Color =
        Color(0xFF000000).copy(alpha = if (isDark) alpha else alpha * 0.6f)

    /** Glow. Coloured light only reads on a dark field; on paper it looks like a printing error. */
    fun halo(alpha: Float): Color = if (isDark) accent.copy(alpha = alpha) else Color.Transparent

    /** Same colour, forced alpha - for 10% accent washes etc. that must exist in both themes. */
    fun on(c: Color, alpha: Float): Color = c.copy(alpha = alpha)

    /** Ink that sits on a filled accent control: dark on bright cyan, white on the accessible light-theme blue. */
    fun inkOn(c: Color): Color = if (isDark) Color(0xFF001D2A) else if (c == accent) Color.White else Color(0xFF101D2D)

    companion object {
        /*
         * "Luxury" here means material depth, not a new hue: the brand law pins the accent to the
         * cool electric cyan (docs/BRAND.md §2), so the upgrade is in the *field* - midnight navy with a
         * cool floor and crisp top light in dark, pale-blue porcelain (never plain white) with a deep
         * cyan-blue in light. Every token crossing below is mirrored into res/values(-night)/colors.xml
         * and design/preview/index.html; tools/check-theme.py fails the build on any drift.
         */
        val Dark = Palette(
            isDark = true,
            bg = Color(0xFF070C1A),
            surface = Color(0xFF0D1729),
            surfaceHigh = Color(0xFF14243B),
            line = Color(0xFF223959),
            hairline = Color(0x0EFFFFFF),
            well = Color(0xFF050810),
            bezelTop = Color(0xFF2C4D73),
            bezelBottom = Color(0xFF0A1526),
            text = Color(0xFFF1F7FF),
            muted = Color(0xFFA9C1DC),
            faint = Color(0xFF718CA9),
            accent = Color(0xFF27D7FF),
            accentDeep = Color(0xFF0095BE),
            accentInk = Color(0xFF001D2A),
            info = Color(0xFF8BD9F5),
            warn = Color(0xFFF6B14A),
            danger = Color(0xFFFF6B7A),
            raisedTop = Color(0xFFFFFFFF),
            raisedBottom = Color(0xFF000000),
            dangerTop = Color(0xFFFF8595),
            dangerBottom = Color(0xFFB52939),
            dangerInk = Color(0xFFFF6B7A),
            gradeA = Color(0xFF27D7FF),
        )

        val Light = Palette(
            isDark = false,
            // porcelain, not white: a cool blue undertone separates the canvas from plain paper.
            // "default Android calculator" - the flat white background the user complained about was
            // exactly this family of tokens staring at #F5F7F9/#FFFFFF in daylight.
            bg = Color(0xFFF1F6FC),
            surface = Color(0xFFFCFEFF),
            surfaceHigh = Color(0xFFE5EFF8),
            line = Color(0xFFCBD9E7),
            // ink-tinted, not pure black: a 5.5% navy line on porcelain gives a soft blue-grey edge.
            // like a printing defect, while the same alpha of the text colour reads as a clean edge.
            hairline = Color(0x0E182A3B),
            well = Color(0xFFDCE8F3),
            bezelTop = Color(0xFFFFFFFF),
            bezelBottom = Color(0xFFC5D5E5),
            text = Color(0xFF101D2D),
            muted = Color(0xFF41546A),
            faint = Color(0xFF667C96),
            // Deep blue-cyan for daylight, deliberately dark enough for readable labels and controls.
            accent = Color(0xFF006B8F),
            accentDeep = Color(0xFF004E6B),
            accentInk = Color(0xFFFFFFFF),
            info = Color(0xFF075B83),
            warn = Color(0xFF8A5A00),
            danger = Color(0xFFB3382E),
            raisedTop = Color(0xFFFFFFFF),
            raisedBottom = Color(0xFFD8E0D3),
            dangerTop = Color(0xFFDD564B),
            dangerBottom = Color(0xFFA12C24),
            dangerInk = Color(0xFFA12C24),
            gradeA = Color(0xFF006B8F),
        )
    }
}

/** Screens read the palette through this; `MeelanoTheme` installs the right one for the mode. */
val LocalPalette = compositionLocalOf { Palette.Dark }

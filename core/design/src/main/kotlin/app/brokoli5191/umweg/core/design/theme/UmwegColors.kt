package app.brokoli5191.umweg.core.design.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * The ink-on-paper palette (docs/SPEC.md, section 2). The palette is the identity, so
 * dynamic color is never used. `res/values(-night)/umweg_colors.xml` mirrors the tokens for
 * the window background and platform dialogs; `ColorTokensTest` keeps both in sync.
 */
@Immutable
data class UmwegColors(
    /** Background. */
    val paper: Color,
    /** Sheets and cards. */
    val paperRaised: Color,
    /** Primary text, navigation banner background. */
    val ink: Color,
    /** Secondary text. */
    val inkMuted: Color,
    /** Accent: everything interactive or drawn (route, glyphs). */
    val pen: Color,
    /** The dashed direct route. */
    val penDim: Color,
    /** Hairlines. */
    val rule: Color,
    /** Errors, in red ink. Not part of the spec's table; Material needs an error role. */
    val error: Color,
    val isDark: Boolean,
) {
    /** The 1 dp ink hairline at 15 % that replaces shadows (bottom sheets). */
    val hairline: Color get() = ink.copy(alpha = 0.15f)
}

val LightUmwegColors = UmwegColors(
    paper = Color(0xFFFBF8EC),
    paperRaised = Color(0xFFFFFDF4),
    ink = Color(0xFF17171A),
    // The spec's #86837A reaches only 3.6:1 on paper. Darkened along the same hue to pass
    // WCAG AA for body text (4.5:1); see ContrastTest.
    inkMuted = Color(0xFF726F68),
    pen = Color(0xFF2236C4),
    // The spec's #9A988F reaches only 2.7:1 on paper. Darkened along the same hue to the
    // 3:1 WCAG 2.1 asks of graphics (SC 1.4.11); see ContrastTest.
    penDim = Color(0xFF939087),
    rule = Color(0xFF17171A).copy(alpha = 0.85f),
    error = Color(0xFFA8352B),
    isDark = false,
)

val DarkUmwegColors = UmwegColors(
    paper = Color(0xFF14151A),
    paperRaised = Color(0xFF1C1D24),
    ink = Color(0xFFECE8DA),
    inkMuted = Color(0xFF9C998F),
    // Lifted: the light-mode blue fails contrast on dark paper.
    pen = Color(0xFF8FA3FF),
    // The spec's #5A5C66 reaches only 2.5:1 on paper. Lightened along the same hue to 3:1.
    penDim = Color(0xFF60626D),
    rule = Color(0xFFECE8DA).copy(alpha = 0.70f),
    error = Color(0xFFF2A497),
    isDark = true,
)

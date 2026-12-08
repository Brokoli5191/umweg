package app.brokoli5191.umweg.core.design.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * The three palettes (docs/SPEC.md, section 2): ink on paper, light ink on night paper, and
 * white on black with the map in greys. The appearance in the settings picks one.
 */
enum class Palette {
    Light,
    Dark,
    Grey,
    ;

    /** The tokens of this palette. */
    val colors: UmwegColors
        get() = when (this) {
            Light -> LightUmwegColors
            Dark -> DarkUmwegColors
            Grey -> GreyUmwegColors
        }
}

/**
 * The tokens of one [Palette] (docs/SPEC.md, section 2). The palette is the identity, so
 * dynamic color is never used. `res/values/umweg_colors.xml` mirrors the tokens for the window
 * background, the splash screen and platform dialogs; `ColorTokensTest` keeps both in sync.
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
    /**
     * Red ink, for every note that reports a failure (docs/SPEC.md, section 2), in all three
     * palettes; also Material's error role.
     */
    val error: Color,
    val palette: Palette,
    /**
     * The 1 dp ink hairline that replaces shadows (bottom sheets): ink at 15 %, or more where
     * sheets are the same black as the ground beneath them.
     */
    val hairline: Color = ink.copy(alpha = 0.15f),
) {
    /** Light ink on a dark ground: the dark and the grey palette. */
    val isDark: Boolean get() = palette != Palette.Light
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
    palette = Palette.Light,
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
    palette = Palette.Dark,
)

/**
 * White on black for AMOLED screens, the map in greys (docs/SPEC.md, section 2). Sheets are the
 * black of the ground; a stronger hairline sets them apart. Pictures keep their colors and
 * errors stay red.
 */
val GreyUmwegColors = UmwegColors(
    paper = Color(0xFF000000),
    paperRaised = Color(0xFF000000),
    ink = Color(0xFFFFFFFF),
    // 7.4:1 on black; see ContrastTest.
    inkMuted = Color(0xFF999999),
    pen = Color(0xFFFFFFFF),
    // 9.7:1 on black, and 3:1 on the lightest grey of the map (the streets, #575757): the
    // direct route runs along streets; see ContrastTest.
    penDim = Color(0xFFB0B0B0),
    rule = Color(0xFFFFFFFF).copy(alpha = 0.70f),
    // A clear red, not the dark palette's salmon: 5.9:1 on black.
    error = Color(0xFFFF3B3B),
    palette = Palette.Grey,
    hairline = Color(0xFFFFFFFF).copy(alpha = 0.30f),
)

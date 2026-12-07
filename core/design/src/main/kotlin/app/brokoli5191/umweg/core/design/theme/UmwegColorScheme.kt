package app.brokoli5191.umweg.core.design.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

/**
 * Maps the palette onto every Material 3 color role, so no Material default (and no
 * dynamic color) leaks into the UI. Material is only the component base.
 */
internal fun UmwegColors.toColorScheme(): ColorScheme {
    val penWash = lerp(paper, pen, 0.14f)
    val inkWash = lerp(paper, ink, 0.08f)
    // The fixed roles are identical in light and dark schemes by definition.
    val fixed = LightUmwegColors
    val fixedPen = lerp(fixed.paper, fixed.pen, 0.14f)
    val fixedPenDim = lerp(fixed.paper, fixed.pen, 0.30f)
    val fixedInk = lerp(fixed.paper, fixed.ink, 0.08f)
    val fixedInkDim = lerp(fixed.paper, fixed.ink, 0.18f)
    return ColorScheme(
        primary = pen,
        onPrimary = paper,
        primaryContainer = penWash,
        onPrimaryContainer = ink,
        inversePrimary = when (palette) {
            Palette.Light -> DarkUmwegColors.pen
            Palette.Dark -> LightUmwegColors.pen
            // On the white of the inverse surface the grey palette draws in black.
            Palette.Grey -> paper
        },
        secondary = ink,
        onSecondary = paper,
        secondaryContainer = inkWash,
        onSecondaryContainer = ink,
        tertiary = pen,
        onTertiary = paper,
        tertiaryContainer = penWash,
        onTertiaryContainer = ink,
        background = paper,
        onBackground = ink,
        surface = paper,
        onSurface = ink,
        surfaceVariant = inkWash,
        onSurfaceVariant = inkMuted,
        // Tinting by elevation is off: surfaces stay paper.
        surfaceTint = paper,
        inverseSurface = ink,
        inverseOnSurface = paper,
        error = error,
        onError = paper,
        errorContainer = lerp(paper, error, 0.14f),
        onErrorContainer = ink,
        outline = rule,
        outlineVariant = hairline,
        scrim = if (isDark) Color.Black else ink,
        surfaceBright = paperRaised,
        surfaceDim = if (isDark) lerp(paper, Color.Black, 0.25f) else lerp(paper, ink, 0.06f),
        surfaceContainer = paperRaised,
        surfaceContainerHigh = lerp(paperRaised, ink, 0.04f),
        surfaceContainerHighest = lerp(paperRaised, ink, 0.07f),
        surfaceContainerLow = paperRaised,
        surfaceContainerLowest = paperRaised,
        primaryFixed = fixedPen,
        primaryFixedDim = fixedPenDim,
        onPrimaryFixed = fixed.ink,
        onPrimaryFixedVariant = fixed.pen,
        secondaryFixed = fixedInk,
        secondaryFixedDim = fixedInkDim,
        onSecondaryFixed = fixed.ink,
        onSecondaryFixedVariant = fixed.inkMuted,
        tertiaryFixed = fixedPen,
        tertiaryFixedDim = fixedPenDim,
        onTertiaryFixed = fixed.ink,
        onTertiaryFixedVariant = fixed.pen,
    )
}

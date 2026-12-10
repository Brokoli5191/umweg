package app.brokoli5191.umweg.core.design.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalRippleThemeConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RippleDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalLayoutDirection
import app.brokoli5191.umweg.core.design.font.HandFont
import app.brokoli5191.umweg.core.design.font.UiFont
import app.brokoli5191.umweg.core.design.text.uiScriptCode

private val LocalUmwegColors = staticCompositionLocalOf { LightUmwegColors }
private val LocalUiFont = staticCompositionLocalOf { UiFont(HandFont.family, isHand = true) }

/**
 * The app theme: one of the three palettes; the hand font for all of the app's text, titles and
 * body text alike, or what stands in for it in a script it does not cover (only the map's credits
 * and the license texts stay in the system sans, [SystemSans]); and Material 3 as the component
 * base with every color, type and shape role overridden. No dynamic color. Ink is the content
 * color, and focus draws a ring in ink over paper.
 *
 * @param palette the appearance set in the settings; the app passes it. Without it (previews,
 *   tests) the night mode picks the paper or the night palette.
 */
@Composable
fun UmwegTheme(
    palette: Palette = if (isSystemInDarkTheme()) Palette.Dark else Palette.Light,
    content: @Composable () -> Unit,
) {
    val colors = palette.colors
    val font = HandFont.forScript(uiScriptCode())
    val colorScheme = remember(colors) { colors.toColorScheme() }
    val layoutDirection = LocalLayoutDirection.current
    val typography = remember(font, layoutDirection) { umwegTypography(font, layoutDirection) }
    CompositionLocalProvider(
        LocalUmwegColors provides colors,
        LocalUiFont provides font,
        // Outside a Surface nothing sets the content color, and the ripple's pressed state falls
        // back to black: invisible on the dark and grey grounds.
        LocalContentColor provides colors.ink,
        // Keyboard and D-pad focus draws a ring (ColorScheme.secondary outside, onSecondary
        // inside: ink and paper) instead of a faint wash, so it shows in all three looks.
        LocalRippleThemeConfiguration provides RippleDefaults.InsetFocusRingThemeConfiguration,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            shapes = UmwegShapes,
            content = content,
        )
    }
}

/** Access to the Umweg tokens inside [UmwegTheme]. */
object UmwegTheme {
    val colors: UmwegColors
        @Composable @ReadOnlyComposable
        get() = LocalUmwegColors.current

    /** The font of the app's text, resolved for the current UI script. */
    val font: UiFont
        @Composable @ReadOnlyComposable
        get() = LocalUiFont.current
}

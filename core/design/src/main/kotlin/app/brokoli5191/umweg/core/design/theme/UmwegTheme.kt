package app.brokoli5191.umweg.core.design.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.res.stringResource
import app.brokoli5191.umweg.core.design.R
import app.brokoli5191.umweg.core.design.font.HandFont
import app.brokoli5191.umweg.core.design.font.TitleFont

private val LocalUmwegColors = staticCompositionLocalOf { LightUmwegColors }
private val LocalTitleFont = staticCompositionLocalOf { TitleFont(HandFont.family, isHand = true) }

/**
 * The app theme: the paper or night palette, the hand font for titles and Material 3 as the
 * component base with every color, type and shape role overridden. No dynamic color.
 */
@Composable
fun UmwegTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colors = if (darkTheme) DarkUmwegColors else LightUmwegColors
    val titleFont = HandFont.forScript(stringResource(R.string.ui_script))
    val colorScheme = remember(colors) { colors.toColorScheme() }
    val typography = remember(titleFont) { umwegTypography(titleFont) }
    CompositionLocalProvider(
        LocalUmwegColors provides colors,
        LocalTitleFont provides titleFont,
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

    /** The title font resolved for the current UI script. */
    val titleFont: TitleFont
        @Composable @ReadOnlyComposable
        get() = LocalTitleFont.current
}

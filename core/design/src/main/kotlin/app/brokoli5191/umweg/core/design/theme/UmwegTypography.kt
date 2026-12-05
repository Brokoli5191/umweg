package app.brokoli5191.umweg.core.design.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.sp
import app.brokoli5191.umweg.core.design.font.HandFont
import app.brokoli5191.umweg.core.design.font.TitleFont

/**
 * Every Material 3 type role, overridden. Display, headline, title and the button label
 * (labelLarge) use the title font (the hand font, or its per-script override); body text,
 * numbers and small labels use the system sans.
 *
 * Body text hyphenates ([Hyphens.Auto], by the language the text is set in: the style's locale
 * list, else the device's). Android's automatic hyphenation is eager: it also breaks a word where
 * a break at a space would do. So titles and small labels, which are short, have no hyphens; a
 * title that has a word wider than its line turns them on for itself (HandTitle). Android adds
 * no automatic hyphens with the simple line breaking Compose uses by default
 * (LineBreak.Strategy.Simple), so titles break as [LineBreak.Heading] (balanced: no single word
 * on the last line) and body text as [LineBreak.Paragraph] (high quality).
 */
internal fun umwegTypography(title: TitleFont, body: FontFamily = FontFamily.Default): Typography {
    val scale = if (title.isHand) HandFont.SIZE_SCALE else 1f

    fun titleStyle(size: Float, lineHeight: Float) = TextStyle(
        fontFamily = title.family,
        fontWeight = FontWeight.Normal,
        fontSynthesis = FontSynthesis.None,
        fontSize = (size * scale).sp,
        lineHeight = (lineHeight * scale).sp,
        letterSpacing = 0.sp,
        lineBreak = LineBreak.Heading,
        hyphens = Hyphens.None,
    )

    fun bodyStyle(
        size: Float,
        lineHeight: Float,
        tracking: Float,
        weight: FontWeight = FontWeight.Normal,
        hyphens: Hyphens = Hyphens.Auto,
    ) =
        TextStyle(
            fontFamily = body,
            fontWeight = weight,
            fontSize = size.sp,
            lineHeight = lineHeight.sp,
            letterSpacing = tracking.sp,
            lineBreak = LineBreak.Paragraph,
            hyphens = hyphens,
        )

    val displayLarge = titleStyle(57f, 64f)
    val displayMedium = titleStyle(45f, 52f)
    val displaySmall = titleStyle(36f, 44f)
    val headlineLarge = titleStyle(32f, 40f)
    val headlineMedium = titleStyle(28f, 36f)
    val headlineSmall = titleStyle(24f, 32f)
    val titleLarge = titleStyle(22f, 28f)
    val titleMedium = titleStyle(16f, 24f)
    val titleSmall = titleStyle(14f, 20f)
    val labelLarge = titleStyle(14f, 20f)
    val labelMedium = bodyStyle(12f, 16f, 0.5f, FontWeight.Medium, Hyphens.None)
    val labelSmall = bodyStyle(11f, 16f, 0.5f, FontWeight.Medium, Hyphens.None)
    val bodyLarge = bodyStyle(16f, 24f, 0.5f)
    val bodyMedium = bodyStyle(14f, 20f, 0.25f)
    val bodySmall = bodyStyle(12f, 16f, 0.4f)

    // The hand font has a single weight, so its emphasized roles equal the regular ones.
    return Typography(
        displayLarge = displayLarge,
        displayMedium = displayMedium,
        displaySmall = displaySmall,
        headlineLarge = headlineLarge,
        headlineMedium = headlineMedium,
        headlineSmall = headlineSmall,
        titleLarge = titleLarge,
        titleMedium = titleMedium,
        titleSmall = titleSmall,
        bodyLarge = bodyLarge,
        bodyMedium = bodyMedium,
        bodySmall = bodySmall,
        labelLarge = labelLarge,
        labelMedium = labelMedium,
        labelSmall = labelSmall,
        displayLargeEmphasized = displayLarge,
        displayMediumEmphasized = displayMedium,
        displaySmallEmphasized = displaySmall,
        headlineLargeEmphasized = headlineLarge,
        headlineMediumEmphasized = headlineMedium,
        headlineSmallEmphasized = headlineSmall,
        titleLargeEmphasized = titleLarge,
        titleMediumEmphasized = titleMedium,
        titleSmallEmphasized = titleSmall,
        bodyLargeEmphasized = bodyLarge.copy(fontWeight = FontWeight.Medium),
        bodyMediumEmphasized = bodyMedium.copy(fontWeight = FontWeight.Medium),
        bodySmallEmphasized = bodySmall.copy(fontWeight = FontWeight.Medium),
        labelLargeEmphasized = labelLarge,
        labelMediumEmphasized = labelMedium.copy(fontWeight = FontWeight.SemiBold),
        labelSmallEmphasized = labelSmall.copy(fontWeight = FontWeight.SemiBold),
    )
}

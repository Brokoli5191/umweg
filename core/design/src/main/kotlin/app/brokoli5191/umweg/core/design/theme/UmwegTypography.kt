package app.brokoli5191.umweg.core.design.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import app.brokoli5191.umweg.core.design.font.UiFont
import kotlin.math.max

/**
 * Every Material 3 type role, overridden, and all of them in one [font]: the hand font, or what
 * [app.brokoli5191.umweg.core.design.font.HandFont] resolves for a script it does not cover.
 * Display, headline, title and the button label (labelLarge) are titles; body text, numbers
 * and the small labels are text. The few texts that stay in the system sans take [SystemSans].
 *
 * A fallback font is set at Material's sizes, line heights and tracking (titles without
 * tracking). The hand font's letters are small for their size, so it is set larger, by its
 * [UiFont.sizeScale], and with no tracking: it has none of its own to undo. Titles keep
 * Material's proportions. Text has the small roles a size up (labelMedium and bodySmall from
 * 13 sp, labelSmall from 12 sp), and its lines [HAND_TEXT_LINE_HEIGHT] times its size apart.
 *
 * Body text hyphenates ([Hyphens.Auto], by the language the text is set in: the style's locale
 * list, else the device's). Android's automatic hyphenation is eager: it also breaks a word where
 * a break at a space would do. So titles and small labels, which are short, have no hyphens; a
 * title that has a word wider than its line turns them on for itself (HandTitle). Android adds
 * no automatic hyphens with the simple line breaking Compose uses by default
 * (LineBreak.Strategy.Simple), so titles break as [LineBreak.Heading] (balanced: no single word
 * on the last line) and body text as [LineBreak.Paragraph] (high quality).
 *
 * Each paragraph takes its direction from its own text, and stands at the start edge of
 * [layoutDirection] (TextEdges.kt).
 */
internal fun umwegTypography(font: UiFont, layoutDirection: LayoutDirection): Typography {
    val scale = font.sizeScale
    val align = layoutDirection.startAlign()

    fun style(
        size: Float,
        lineHeight: Float,
        tracking: Float,
        lineBreak: LineBreak,
        hyphens: Hyphens,
        weight: FontWeight,
    ) = TextStyle(
        fontFamily = font.family,
        fontWeight = weight,
        // A single weight: bold or italic would be smeared, not drawn.
        fontSynthesis = FontSynthesis.None,
        fontSize = size.sp,
        lineHeight = lineHeight.sp,
        letterSpacing = tracking.sp,
        lineBreak = lineBreak,
        hyphens = hyphens,
        textAlign = align,
        textDirection = TextDirection.Content,
    )

    // The hand font's lines are never closer than its own line box, also the large titles, whose
    // Material line height is tighter (1.12 to 1.22 of the size).
    fun titleStyle(size: Float, lineHeight: Float): TextStyle {
        val handLines = if (font.isHand) size * scale * HAND_TEXT_LINE_HEIGHT else 0f
        return style(size * scale, max(lineHeight * scale, handLines), 0f, LineBreak.Heading, Hyphens.None, FontWeight.Normal)
    }

    // Material's size, line height and tracking; the hand font sets it from handSize.
    fun textStyle(size: Float, lineHeight: Float, tracking: Float, handSize: Float, hyphens: Hyphens, weight: FontWeight) =
        if (font.isHand) {
            val handSp = handSize * scale
            style(handSp, handSp * HAND_TEXT_LINE_HEIGHT, 0f, LineBreak.Paragraph, hyphens, weight)
        } else {
            style(size, lineHeight, tracking, LineBreak.Paragraph, hyphens, weight)
        }

    fun bodyStyle(size: Float, lineHeight: Float, tracking: Float, handSize: Float = size) =
        textStyle(size, lineHeight, tracking, handSize, Hyphens.Auto, FontWeight.Normal)

    fun labelStyle(size: Float, lineHeight: Float, handSize: Float) =
        textStyle(size, lineHeight, 0.5f, handSize, Hyphens.None, FontWeight.Medium)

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
    val labelMedium = labelStyle(12f, 16f, handSize = 13f)
    val labelSmall = labelStyle(11f, 16f, handSize = 12f)
    val bodyLarge = bodyStyle(16f, 24f, 0.5f)
    val bodyMedium = bodyStyle(14f, 20f, 0.2f)
    val bodySmall = bodyStyle(12f, 16f, 0.4f, handSize = 13f)

    // The hand font has a single weight, so its emphasized roles equal the regular ones; a
    // fallback sans has the weights.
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

/**
 * The distance between the lines of the hand font's text, in its size: the font's own line box
 * (0.914 em above the baseline, 0.311 below, no gap). So the lines of a paragraph lie as far
 * apart as single lines set one under the other (a single line is as tall as the line box), and
 * a screen's text has one even rhythm. Its lowercase letters are small and its ascenders short,
 * so the 1.43 to 1.5 of Material's body text would leave wide gaps between its lines. Lines do
 * not touch: the deepest descender (g, j: 0.302) and the tallest mark on a capital (Â, Ŝ: 0.904)
 * take 1.206. UmwegTypographyTest checks it against the font file.
 */
internal const val HAND_TEXT_LINE_HEIGHT: Float = 1.225f

/**
 * The texts that are not set in the hand font (docs/SPEC.md, section 2, "Typography"), in the
 * system sans, whatever the UI language.
 */
object SystemSans {
    /**
     * The basemap's credits, written over the map: the map is not the hand font's place, and
     * MapLibre's own labels on it are not ours either.
     */
    val mapCredits: TextStyle = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.5.sp,
        lineBreak = LineBreak.Paragraph,
        hyphens = Hyphens.None,
        textDirection = TextDirection.Content,
    )

    /**
     * A license's own text on the open-source licenses page: long legal text, to be read through,
     * so at its own start, also in a layout of the other direction (TextEdges.kt).
     */
    val licenseText: TextStyle = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.2.sp,
        lineBreak = LineBreak.Paragraph,
        hyphens = Hyphens.Auto,
        textAlign = TextAlign.Start,
        textDirection = TextDirection.Content,
    )
}

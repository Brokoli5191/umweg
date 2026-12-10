package app.brokoli5191.umweg.core.design.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import app.brokoli5191.umweg.core.design.font.HandFont
import app.brokoli5191.umweg.core.design.font.TrueTypeGlyphBounds
import app.brokoli5191.umweg.core.design.font.TrueTypeMetrics
import app.brokoli5191.umweg.core.design.font.UiFont
import app.brokoli5191.umweg.core.design.repoRoot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Which family and size every type role is set in (docs/SPEC.md, section 2, "Typography"): all
 * of them in the hand font, or all in what stands in for it where the UI's script is one it does
 * not cover; and the few texts that stay in the system sans.
 */
class UmwegTypographyTest {
    private val material = Typography()
    private val hand = umwegTypography(HandFont.forScript("Latn"), LayoutDirection.Ltr)
    // Zzzz: ISO 15924 for a script without a code, which no font stands in for.
    private val fallback = umwegTypography(HandFont.forScript("Zzzz"), LayoutDirection.Ltr)

    @Test
    fun everyRoleIsInTheHandFontForALatinScriptUi() {
        for ((name, style) in hand.all()) {
            assertEquals(name, HandFont.family, style.fontFamily)
            // A single weight: nothing is made bold or slanted from it.
            assertEquals(name, FontSynthesis.None, style.fontSynthesis)
            assertEquals(name, 0.sp, style.letterSpacing)
        }
    }

    @Test
    fun aScriptTheHandFontDoesNotCoverHasEveryRoleInTheSystemSansAtMaterialsSizes() {
        for ((name, style) in fallback.regular()) {
            val m = material.regular().getValue(name)
            assertEquals(name, FontFamily.SansSerif, style.fontFamily)
            assertEquals(name, m.fontSize, style.fontSize)
            assertEquals(name, m.lineHeight, style.lineHeight)
            assertEquals(name, if (name in TITLES) 0.sp else m.letterSpacing, style.letterSpacing)
        }
        for ((name, style) in fallback.emphasized()) assertEquals(name, FontFamily.SansSerif, style.fontFamily)
    }

    @Test
    fun aFontForAScriptSetsEveryRole() {
        val other = umwegTypography(UiFont(FontFamily.Serif, isHand = false), LayoutDirection.Ltr)
        for ((name, style) in other.all()) assertEquals(name, FontFamily.Serif, style.fontFamily)
    }

    @Test
    fun theHandFontIsSetLargerWithLineSpacingOfItsOwn() {
        for ((name, style) in hand.regular()) {
            val m = material.regular().getValue(name)
            if (name in TITLES) {
                assertEquals(name, m.fontSize.value * HandFont.SIZE_SCALE, style.fontSize.value, EPSILON)
                if (name in MIXED_CASE_TITLES) {
                    // Material's line height, or the font's line box where that is tighter.
                    val lineBox = m.fontSize.value * HandFont.SIZE_SCALE * HAND_TEXT_LINE_HEIGHT
                    assertEquals(name, maxOf(m.lineHeight.value * HandFont.SIZE_SCALE, lineBox), style.lineHeight.value, EPSILON)
                } else {
                    // The lowercase titles: the one line height of their own, not Material's.
                    assertEquals(name, m.fontSize.value * HandFont.SIZE_SCALE * HAND_TITLE_LINE_HEIGHT, style.lineHeight.value, EPSILON)
                }
            } else {
                assertTrue(name, style.fontSize.value >= m.fontSize.value * HandFont.SIZE_SCALE - EPSILON)
                assertEquals(name, style.fontSize.value * HAND_TEXT_LINE_HEIGHT, style.lineHeight.value, EPSILON)
            }
        }
    }

    @Test
    fun theHandFontIsSetAtTheChosenSizeAndLineSpacing() {
        // Chosen for Umweg Hand 1.100 from the gallery (tools/gallery), at font scale 1.0 and 2.0:
        // a change is a decision, not a side effect.
        assertEquals(1.45f, HandFont.SIZE_SCALE, 0f)
        assertEquals(1.225f, HAND_TEXT_LINE_HEIGHT, 0f)
        assertEquals(1.12f, HAND_TITLE_LINE_HEIGHT, 0f)
    }

    @Test
    fun theLinesOfALowercaseTitleNeverTouchAndAreCloserThanTheTextLines() {
        val file = repoRoot.resolve("design/font/hand_regular.ttf")
        val font = TrueTypeMetrics.read(file)
        val em = font.unitsPerEm.toFloat()
        val bounds = TrueTypeGlyphBounds.read(file)
        // What HandTitle can hold after lowercasing: the lowercase letters and the caseless
        // characters of ASCII, Latin-1 and Latin Extended-A, and general punctuation and the euro.
        val titleCodePoints = bounds.filterKeys { c ->
            (c in 0x20..0x7E || c in 0xA0..0x17F || c in 0x2010..0x205E || c == 0x20AC) &&
                !Character.isUpperCase(c) && !Character.isTitleCase(c)
        }
        assertTrue("a-z, digits, Latin-1 and Latin Extended-A: ${titleCodePoints.size}", ('a'..'z').all { it.code in titleCodePoints } && ('0'..'9').all { it.code in titleCodePoints } && 'ĥ'.code in titleCodePoints && 'ß'.code in titleCodePoints && titleCodePoints.size > 150)
        val tallest = titleCodePoints.maxBy { it.value.top }
        val deepest = titleCodePoints.minBy { it.value.bottom }
        // ĥ (the circumflex on the h) is the tallest and g the deepest: 0.791 and 0.302 em.
        assertEquals("tallest ${String(Character.toChars(tallest.key))}", 791, tallest.value.top)
        assertEquals("deepest ${String(Character.toChars(deepest.key))}", -302, deepest.value.bottom)
        val clearance = (tallest.value.top - deepest.value.bottom) / em
        // The ink of one line is clear of the ink of the next, by a small margin (0.01 to 0.04 em).
        assertTrue("$HAND_TITLE_LINE_HEIGHT em apart, ink reaches $clearance", HAND_TITLE_LINE_HEIGHT >= clearance + 0.01f)
        assertTrue("no wider than it needs to be: $HAND_TITLE_LINE_HEIGHT for $clearance", HAND_TITLE_LINE_HEIGHT <= clearance + 0.04f)
        assertTrue(HAND_TITLE_LINE_HEIGHT < HAND_TEXT_LINE_HEIGHT)
        // The room above the first baseline (the line's ascent in proportion, see lineHeightStyle) holds the tallest mark.
        val ascentRoom = HAND_TITLE_LINE_HEIGHT * font.typoAscender / (font.typoAscender - font.typoDescender + font.typoLineGap)
        assertTrue("room above the baseline $ascentRoom for ${tallest.value.top / em}", ascentRoom >= tallest.value.top / em)
    }

    @Test
    fun theLinesOfTextAreAsFarApartAsTheFontsOwnLinesAndNeverTouch() {
        val font = TrueTypeMetrics.read(repoRoot.resolve("design/font/hand_regular.ttf"))
        val em = font.unitsPerEm.toFloat()
        // Android takes the line box from the OS/2 typo values (the font asks for it), not the hhea
        // ones: they must say the same.
        assertTrue("USE_TYPO_METRICS", font.usesTypoMetrics)
        assertEquals(font.ascender, font.typoAscender)
        assertEquals(font.descender, font.typoDescender)
        assertEquals(font.lineGap, font.typoLineGap)
        // The font's line box: a paragraph's lines lie as close as single lines one under the other.
        assertEquals(font.typoLineBox, HAND_TEXT_LINE_HEIGHT, EPSILON)
        // Every glyph fits a line: one line's marks do not reach the descenders of the line
        // above, and a single line, as tall as the line box, cuts no glyph.
        assertTrue("glyphs ${font.yMin}..${font.yMax}", (font.yMax - font.yMin) / em <= HAND_TEXT_LINE_HEIGHT)
        assertTrue("glyphs ${font.yMin}..${font.yMax}", font.yMax <= font.ascender && font.yMin >= font.descender)
    }

    @Test
    fun noRoleHasLinesCloserThanTheFontsLineBox() {
        val font = TrueTypeMetrics.read(repoRoot.resolve("design/font/hand_regular.ttf"))
        val roles = hand.all()
        assertEquals(30, roles.size)
        for ((name, style) in roles) {
            // The lowercase titles have their own, closer lines (a test of their own).
            if (name.removeSuffix("Emphasized") in TITLES && name.removeSuffix("Emphasized") !in MIXED_CASE_TITLES) continue
            val box = style.fontSize.value * font.typoLineBox
            assertTrue("$name: line height ${style.lineHeight.value} under the line box $box", style.lineHeight.value >= box - EPSILON)
            assertTrue("$name: line height under the glyphs' span", style.lineHeight.value >= style.fontSize.value * font.glyphSpan - EPSILON)
        }
    }

    @Test
    fun theSizesKeepMaterialsOrder() {
        for (typography in listOf(material, hand, fallback)) {
            val sizes = typography.regular().mapValues { it.value.fontSize.value }
            for (group in ORDERS) {
                val inOrder = group.map(sizes::getValue)
                assertEquals(group.toString(), inOrder.sortedDescending(), inOrder)
            }
        }
    }

    @Test
    fun titlesAndLabelsHaveNoHyphensAndBodyTextHas() {
        for (typography in listOf(hand, fallback)) {
            for ((name, style) in typography.regular()) {
                val body = name.startsWith("body")
                assertEquals(name, if (body) Hyphens.Auto else Hyphens.None, style.hyphens)
                assertEquals(name, if (name in TITLES) LineBreak.Heading else LineBreak.Paragraph, style.lineBreak)
            }
        }
    }

    @Test
    fun everyRoleTakesItsDirectionFromItsTextAndStandsAtTheLayoutsStart() {
        for (direction in LayoutDirection.entries) {
            val start = if (direction == LayoutDirection.Rtl) TextAlign.Right else TextAlign.Left
            for ((name, style) in umwegTypography(HandFont.forScript("Latn"), direction).all()) {
                assertEquals("$name, $direction", TextDirection.Content, style.textDirection)
                assertEquals("$name, $direction", start, style.textAlign)
            }
        }
        for (style in listOf(SystemSans.mapCredits, SystemSans.licenseText)) assertEquals(TextDirection.Content, style.textDirection)
        // A license is read through: at the start of its own direction.
        assertEquals(TextAlign.Start, SystemSans.licenseText.textAlign)
    }

    @Test
    fun theMapCreditsAndTheLicenseTextsAreInTheSystemSans() {
        for (style in listOf(SystemSans.mapCredits, SystemSans.licenseText)) {
            assertEquals(FontFamily.Default, style.fontFamily)
        }
        // At Material's sizes: the small label's and the medium body text's.
        assertSameSize(material.labelSmall, SystemSans.mapCredits)
        assertSameSize(material.bodyMedium, SystemSans.licenseText)
        assertEquals(Hyphens.Auto, SystemSans.licenseText.hyphens)
    }

    private fun assertSameSize(expected: TextStyle, actual: TextStyle) {
        assertEquals(expected.fontSize, actual.fontSize)
        assertEquals(expected.lineHeight, actual.lineHeight)
        assertEquals(expected.letterSpacing, actual.letterSpacing)
        assertEquals(expected.fontWeight, actual.fontWeight)
    }

    private fun Typography.regular(): Map<String, TextStyle> = mapOf(
        "displayLarge" to displayLarge,
        "displayMedium" to displayMedium,
        "displaySmall" to displaySmall,
        "headlineLarge" to headlineLarge,
        "headlineMedium" to headlineMedium,
        "headlineSmall" to headlineSmall,
        "titleLarge" to titleLarge,
        "titleMedium" to titleMedium,
        "titleSmall" to titleSmall,
        "bodyLarge" to bodyLarge,
        "bodyMedium" to bodyMedium,
        "bodySmall" to bodySmall,
        "labelLarge" to labelLarge,
        "labelMedium" to labelMedium,
        "labelSmall" to labelSmall,
    )

    private fun Typography.emphasized(): Map<String, TextStyle> = mapOf(
        "displayLargeEmphasized" to displayLargeEmphasized,
        "displayMediumEmphasized" to displayMediumEmphasized,
        "displaySmallEmphasized" to displaySmallEmphasized,
        "headlineLargeEmphasized" to headlineLargeEmphasized,
        "headlineMediumEmphasized" to headlineMediumEmphasized,
        "headlineSmallEmphasized" to headlineSmallEmphasized,
        "titleLargeEmphasized" to titleLargeEmphasized,
        "titleMediumEmphasized" to titleMediumEmphasized,
        "titleSmallEmphasized" to titleSmallEmphasized,
        "bodyLargeEmphasized" to bodyLargeEmphasized,
        "bodyMediumEmphasized" to bodyMediumEmphasized,
        "bodySmallEmphasized" to bodySmallEmphasized,
        "labelLargeEmphasized" to labelLargeEmphasized,
        "labelMediumEmphasized" to labelMediumEmphasized,
        "labelSmallEmphasized" to labelSmallEmphasized,
    )

    private fun Typography.all(): Map<String, TextStyle> = regular() + emphasized()

    private companion object {
        /** The roles set as titles: display, headline, title, and the button label. */
        val TITLES = setOf(
            "displayLarge", "displayMedium", "displaySmall",
            "headlineLarge", "headlineMedium", "headlineSmall",
            "titleLarge", "titleMedium", "titleSmall",
            "labelLarge",
        )

        /**
         * The titles that are not always lowercase, and keep the line box: titleSmall heads the
         * license pages as the license writes it, and wraps; labelLarge sets controls. Every
         * other use of a title role is HandTitle (lowercased), a lowercased control label, a
         * number, or the lowercased hint of a field (TitleRoleUsesTest keeps a new use from being
         * mixed case by accident). The roles not listed here are for lowercased hand titles only.
         */
        val MIXED_CASE_TITLES = setOf("titleSmall", "labelLarge")

        /** Roles from the largest to the smallest. */
        val ORDERS = listOf(
            listOf("displayLarge", "displayMedium", "displaySmall", "headlineLarge", "headlineMedium", "headlineSmall", "titleLarge"),
            listOf("titleLarge", "titleMedium", "titleSmall"),
            listOf("bodyLarge", "bodyMedium", "bodySmall"),
            listOf("labelLarge", "labelMedium", "labelSmall"),
        )

        const val EPSILON = 0.001f
    }
}

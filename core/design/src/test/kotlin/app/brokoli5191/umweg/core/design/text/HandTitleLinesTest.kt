package app.brokoli5191.umweg.core.design.text

import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.umweg.core.design.font.FontCoverage
import app.brokoli5191.umweg.core.design.font.HandFont
import app.brokoli5191.umweg.core.design.theme.HAND_TEXT_LINE_HEIGHT
import app.brokoli5191.umweg.core.design.theme.HAND_TITLE_LINE_HEIGHT
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLog

/**
 * A title's lines lie [HAND_TITLE_LINE_HEIGHT] apart only where the hand font draws all of its
 * letters; a letter from the system's fallback font (its marks reach further) takes Material's
 * line height for the role.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "en-w360dp-h640dp")
class HandTitleLinesTest {
    @get:Rule
    val compose = createComposeRule()

    private val resources get() = ApplicationProvider.getApplicationContext<android.content.Context>().resources

    @Test
    fun theHandFontCoversItsOwnLettersAndNotThai() {
        assertTrue(HandFont.covers("vereinssynagoge kluckygasse 1897", resources))
        assertTrue("marks on h and l", HandFont.covers("ĥĺ ß ö", resources))
        assertTrue("a format character draws nothing", HandFont.covers("a​b", resources))
        assertTrue("spaces draw nothing", HandFont.covers("a\u2009b\u202Fc\u2002d", resources))
        assertFalse("Thai", HandFont.covers("ถนนสุขุมวิท", resources))
        assertFalse("Devanagari", HandFont.covers("दिल्ली", resources))
        assertFalse("Vietnamese stacked marks", HandFont.covers("Việt Nam ế", resources))
        assertFalse("a brace the font lacks", HandFont.covers("a {b}", resources))
        assertFalse("a combining mark", HandFont.covers("é", resources))
    }

    @Test
    fun aTitleWithALetterTheFontLacksTakesMaterialsLineHeight() {
        val tight = TextStyle(
            fontFamily = HandFont.family,
            fontSize = (24f * HandFont.SIZE_SCALE).sp,
            lineHeight = (24f * HandFont.SIZE_SCALE * HAND_TITLE_LINE_HEIGHT).sp,
        )
        assertEquals(tight, tight.titleLines(covered = true))
        val material = Typography().headlineSmall
        assertEquals((material.lineHeight.value * HandFont.SIZE_SCALE), tight.titleLines(covered = false).lineHeight.value, 0.001f)
        // Another family, or a line height that is not the title's, is left as it is.
        val sans = tight.copy(fontFamily = FontFamily.SansSerif)
        assertEquals(sans, sans.titleLines(covered = false))
        val text = tight.copy(lineHeight = (24f * HandFont.SIZE_SCALE * 1.225f).sp)
        assertEquals(text, text.titleLines(covered = false))
    }

    @Test
    fun everyLowercaseTitleRoleFallsBackToWhatVersion110Gave() {
        // 1.1.0: Material's line height at the hand font's size, and not under the font's line box (the large display roles).
        val roles = Typography().let { listOf(it.displayLarge, it.displayMedium, it.displaySmall, it.headlineLarge, it.headlineMedium, it.headlineSmall, it.titleLarge, it.titleMedium) }
        for (m in roles) {
            val size = m.fontSize.value * HandFont.SIZE_SCALE
            val tight = TextStyle(fontFamily = HandFont.family, fontSize = size.sp, lineHeight = (size * HAND_TITLE_LINE_HEIGHT).sp)
            val expected = maxOf(m.lineHeight.value * HandFont.SIZE_SCALE, size * HAND_TEXT_LINE_HEIGHT)
            assertEquals("${m.fontSize}", expected, tight.titleLines(false).lineHeight.value, 0.001f)
        }
    }

    @Test
    fun theLargeDisplayRolesFallBackToTheFontsLineBoxAndNotToTheirTightLines() {
        // displayLarge: Material's 64/57 is 1.123 em, practically the 1.12 the fallback is for.
        val size = 57f * HandFont.SIZE_SCALE
        val tight = TextStyle(fontFamily = HandFont.family, fontSize = size.sp, lineHeight = (size * HAND_TITLE_LINE_HEIGHT).sp)
        assertEquals(size * HAND_TEXT_LINE_HEIGHT, tight.titleLines(false).lineHeight.value, 0.001f)
    }

    @Test
    fun aFontThatCannotBeReadIsUnknownLoggedOnceAndNotReadAgain() {
        var opened = 0
        val coverage = FontCoverage { opened++; throw java.io.IOException("gone") }
        assertNull(coverage.codePoints())
        assertNull(coverage.codePoints())
        assertEquals("read once", 1, opened)
        val logged = ShadowLog.getLogsForTag("HandFont").filter { it.type == android.util.Log.WARN }
        assertEquals("logged once: $logged", 1, logged.size)
    }

    @Test
    fun aReadableFontIsKnown() {
        val file = java.io.File(app.brokoli5191.umweg.core.design.repoRoot, "design/font/hand_regular.ttf")
        val points = FontCoverage { file.inputStream() }.codePoints()
        assertTrue("a is in it", 'a'.code in points.orEmpty())
        assertFalse("Thai is not", 0x0E01 in points.orEmpty())
    }

    private fun pitchOf(title: String): Pair<Float, Float> {
        var fontSize = 0f
        compose.setContent {
            UmwegTheme {
                fontSize = LocalDensity.current.run { MaterialTheme.typography.headlineSmall.fontSize.toPx() }
                HandTitle(title, Modifier.width(120.dp), style = MaterialTheme.typography.headlineSmall)
            }
        }
        compose.waitForIdle()
        val node = compose.onAllNodes(SemanticsMatcher("the title") { it.config.getOrNull(SemanticsProperties.Text) != null }, useUnmergedTree = true).fetchSemanticsNodes().first()
        val results = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(results)
        val layout = results.single()
        assertTrue("two lines or more: ${layout.lineCount}", layout.lineCount >= 2)
        return (layout.getLineBaseline(1) - layout.getLineBaseline(0)) to fontSize
    }

    @Test
    fun aLatinTitleIsSetTight() {
        val (pitch, size) = pitchOf("vereinssynagoge kluckygasse")
        assertEquals(size * HAND_TITLE_LINE_HEIGHT, pitch, 1f)
    }

    @Test
    fun aThaiTitleIsSetAtMaterialsLineHeight() {
        val (pitch, size) = pitchOf("ถนนสุขุมวิท ถนนสุขุมวิท ถนนสุขุมวิท ถนนสุขุมวิท")
        // headlineSmall: 32 sp on 24 sp.
        assertEquals(size * 32f / 24f, pitch, 1.5f)
    }
}

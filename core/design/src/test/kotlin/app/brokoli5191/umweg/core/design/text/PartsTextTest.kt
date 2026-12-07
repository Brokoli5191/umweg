package app.brokoli5191.umweg.core.design.text

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import android.content.Context
import app.brokoli5191.umweg.core.design.R
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Parts joined by a separator on one line, and set as blocks with none where they do not fit. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h640dp")
class PartsTextTest {
    @get:Rule
    val compose = createComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun partsFillLinesAndNeverLeaveASeparatorAtAnEnd() {
        assertEquals(listOf(0..2), breakIntoLines(listOf(10, 10, 10), 5, 100).map { it.range })
        assertEquals(listOf(0..1, 2..2), breakIntoLines(listOf(40, 40, 40), 10, 100).map { it.range })
        assertEquals(listOf(0..0, 1..1, 2..2), breakIntoLines(listOf(90, 90, 90), 10, 100).map { it.range })
        assertEquals(listOf(0..0), breakIntoLines(listOf(500), 10, 100).map { it.range })
    }

    private fun checkAt(scale: Float, widthDp: Int, parts: List<String>) {
        compose.setContent {
            UmwegTheme {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = scale)) {
                    Box(Modifier.width(widthDp.dp)) {
                        PartsText(parts, MaterialTheme.typography.bodyLarge, UmwegTheme.colors.ink)
                    }
                }
            }
        }
        val separator = context.getString(R.string.parts_separator)
        val nodes = compose.onAllNodes(androidx.compose.ui.test.SemanticsMatcher("a text") { it.config.getOrNull(SemanticsProperties.Text) != null }, useUnmergedTree = true)
            .fetchSemanticsNodes()
        // The container's own text comes first; its children are the parts and the separators.
        val children = nodes.drop(1)
        val separators = children.filter { it.layoutInfo.isPlaced && it.config[SemanticsProperties.Text].single().text == separator }.map { it.boundsInRoot }
        val blocks = children.filter { it.config[SemanticsProperties.Text].single().text != separator }.map { it.boundsInRoot }
        assertEquals(parts.size, blocks.size)
        val lines = blocks.map { it.top }.distinct().size
        assertEquals("a separator between two parts of a line", blocks.size - lines, separators.size)
        for (sep in separators) {
            assertTrue("a part ends at the separator", blocks.any { near(it.right, sep.left) && sameLine(it, sep) })
            assertTrue("a part starts at the separator", blocks.any { near(it.left, sep.right) && sameLine(it, sep) })
        }
        val windowPx = widthDp * compose.density.density
        assertTrue("every block lies in the window", blocks.all { it.right <= windowPx + 1 })
        // At the large size on a narrow window they cannot all share a line.
        if (scale >= 2f) assertTrue("the parts are set on more than one line", blocks.map { it.top }.distinct().size > 1)
    }

    @Test
    fun aLongHyphenatedNameBreaksAfterTheHyphenNeverInsideTheLetters() {
        val name = "Maria Hinterhuber-Weißenegger"
        compose.setContent {
            UmwegTheme {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = 2f)) {
                    Box(Modifier.width(240.dp)) {
                        PartsText(listOf(name), MaterialTheme.typography.labelMedium, UmwegTheme.colors.ink)
                    }
                }
            }
        }
        val layouts = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
        compose.onNode(
            androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult),
            useUnmergedTree = true,
        ).fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult].action!!.invoke(layouts)
        val layout = layouts.single()
        val text = layout.layoutInput.text.text
        assertTrue("the name takes more than one line", layout.lineCount > 1)
        for (line in 0 until layout.lineCount - 1) {
            val end = layout.getLineEnd(line, visibleEnd = false)
            assertTrue("line $line ends inside a word of \"$text\"", !(text[end - 1].isLetter() && text[end].isLetter()))
        }
    }

    @Test
    fun theZeroWidthSpaceGoesOnlyAfterAHyphenBetweenLetters() {
        assertEquals("Nussbaum-\u200BWeitzenegger", "Nussbaum-Weitzenegger".breakableAtHyphens())
        assertEquals("1-2 -x a- b", "1-2 -x a- b".breakableAtHyphens())
    }

    private fun showParts(parts: List<String>, widthDp: Int = 360) {
        compose.setContent {
            UmwegTheme {
                Box(Modifier.width(widthDp.dp)) {
                    PartsText(parts, MaterialTheme.typography.labelMedium, UmwegTheme.colors.ink, Modifier.testTag("parts"))
                }
            }
        }
    }

    private fun textNodes() = compose.onAllNodes(SemanticsMatcher("a text") { it.config.getOrNull(SemanticsProperties.Text) != null }, useUnmergedTree = true)
        .fetchSemanticsNodes().drop(1)

    @Test
    fun partsInDifferentFontsShareTheirBaselineWithTheSeparator() {
        showParts(listOf("Bild von 山田太郎", "CC BY-SA 4.0", "3,4 km"))
        val baselines = textNodes().filter { it.layoutInfo.isPlaced }.map { node ->
            val layouts = mutableListOf<TextLayoutResult>()
            node.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(layouts)
            node.boundsInRoot.top + layouts.single().getLineBaseline(0)
        }
        assertEquals("three parts and two separators", 5, baselines.size)
        for (b in baselines) assertTrue("baselines $baselines", kotlin.math.abs(b - baselines.first()) < 1f)
    }

    @Test
    fun blankPartsAreLeftOutWithTheirSeparatorForTheEyeAndForTalkBack() {
        val separator = context.getString(R.string.parts_separator)
        var shown by androidx.compose.runtime.mutableStateOf(listOf("x"))
        compose.setContent { UmwegTheme { PartsText(shown, MaterialTheme.typography.labelMedium, UmwegTheme.colors.ink, Modifier.testTag("parts")) } }
        for (parts in listOf(listOf("Picture by Ana", ""), listOf("", "CC BY-SA 4.0"), listOf("Picture by Ana", " ", "CC BY-SA 4.0"))) {
            shown = parts
            compose.waitForIdle()
            val kept = parts.filter { it.isNotBlank() }
            assertEquals(kept.joinToString(separator), compose.onNodeWithTag("parts").fetchSemanticsNode().config[SemanticsProperties.Text].single().text)
            assertEquals(kept.size, textNodes().filter { it.config[SemanticsProperties.Text].single().text != separator }.size)
            assertEquals("a separator only between kept parts", kept.size - 1, textNodes().count { it.config[SemanticsProperties.Text].single().text == separator })
        }
    }

    @Test
    fun noPartsLeftDrawNothingAndSayNothing() {
        showParts(listOf("", "  "))
        val node = compose.onNodeWithTag("parts").fetchSemanticsNode()
        assertEquals(null, node.config.getOrNull(SemanticsProperties.Text))
        assertEquals(0, node.size.height)
        assertEquals(0, textNodes().size)
    }

    @Test
    fun aRowAsTallAsItsContentHoldsPartsThatWrapToTwoLines() {
        compose.setContent {
            UmwegTheme {
                Box(Modifier.width(150.dp)) {
                    Row(Modifier.height(IntrinsicSize.Min).testTag("row")) {
                        PartsText(listOf("Picture by Ana Roth", "CC BY-SA 4.0"), MaterialTheme.typography.labelMedium, UmwegTheme.colors.ink, Modifier.testTag("parts"))
                    }
                }
            }
        }
        val row = compose.onNodeWithTag("row").getBoundsInRoot()
        assertTrue("the parts take two lines", textNodes().map { it.boundsInRoot.top }.distinct().size == 2)
        // The parts' own box is cut to the row's height, so look at where the second line ends.
        val lowest = textNodes().maxOf { it.boundsInRoot.bottom }
        assertTrue("the row ${row.bottom} holds the second line down to $lowest px", lowest <= row.bottom.value * compose.density.density + 1)
    }

    private fun near(a: Float, b: Float) = kotlin.math.abs(a - b) < 1.5f

    private fun sameLine(a: Rect, b: Rect) = a.top < b.bottom && b.top < a.bottom

    private val english = listOf("3.4 km", "41 min", "+12 min detour")
    private val german = listOf("3,4 km", "41 Min.", "+12 Min. Umweg")

    @Test
    fun englishPartsAtNormalSizeOnASmallPhone() = checkAt(1f, 320, english)

    @Test
    fun englishPartsAtLargeSizeOnASmallPhone() = checkAt(2f, 320, english)

    @Test
    @Config(qualifiers = "de-w360dp-h640dp")
    fun germanPartsAtNormalSizeOnASmallPhone() = checkAt(1f, 320, german)

    @Test
    @Config(qualifiers = "de-w360dp-h640dp")
    fun germanPartsAtLargeSizeOnASmallPhone() = checkAt(2f, 320, german)
}

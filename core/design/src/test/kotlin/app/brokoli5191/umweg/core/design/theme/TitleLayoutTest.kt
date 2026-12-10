package app.brokoli5191.umweg.core.design.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.TextUnit
import app.brokoli5191.umweg.core.design.font.TrueTypeGlyphBounds
import app.brokoli5191.umweg.core.design.repoRoot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * What Compose does with a title's line height on a laid-out title (measured with the same text
 * stack the app uses): the lines of a wrapped title lie [HAND_TITLE_LINE_HEIGHT] apart, and the
 * title's own box does not move. The first line keeps the font's own ascent above its baseline
 * (the room for the tallest mark) and the last its own descent below, with no LineHeightStyle
 * set, so a single line is as tall as before and the space above and below a title is the same
 * as with Material's line height; only the gap between lines closes.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "en")
class TitleLayoutTest {
    @get:Rule
    val compose = createComposeRule()

    private class Measured(val oneLine: TextLayoutResult, val twoLines: TextLayoutResult, val pixelsPerEm: Float, val tightLine: Float)

    private fun measure(): Measured {
        lateinit var result: Measured
        compose.setContent {
            UmwegTheme {
                val measurer = rememberTextMeasurer()
                val style = MaterialTheme.typography.headlineSmall
                val size = LocalDensity.current.run { style.fontSize.toPx() }
                val wide = Constraints(maxWidth = 100_000)
                val narrow = Constraints(maxWidth = (size * 9).toInt())
                result = Measured(
                    oneLine = measurer.measure("vereinssynagoge", style, constraints = wide),
                    twoLines = measurer.measure("vereinssynagoge kluckygasse", style, constraints = narrow),
                    pixelsPerEm = size,
                    tightLine = LocalDensity.current.run { style.lineHeight.toPx() },
                )
            }
        }
        compose.waitForIdle()
        return result
    }

    @Test
    fun theLinesOfAWrappedTitleLieTheTitleLineHeightApart() {
        val m = measure()
        assertEquals(2, m.twoLines.lineCount)
        val pitch = m.twoLines.getLineBaseline(1) - m.twoLines.getLineBaseline(0)
        // Whole pixels: the line height is rounded up.
        assertEquals(m.pixelsPerEm * HAND_TITLE_LINE_HEIGHT, pitch, 1f)
    }

    @Test
    fun theInkOfTwoLinesDoesNotTouch() {
        val m = measure()
        val bounds = TrueTypeGlyphBounds.read(repoRoot.resolve("design/font/hand_regular.ttf"))
        val reach = (bounds.getValue('ĥ'.code).top - bounds.getValue('g'.code).bottom) / 1000f
        val pitch = m.twoLines.getLineBaseline(1) - m.twoLines.getLineBaseline(0)
        assertTrue("pitch $pitch px, ink reaches ${reach * m.pixelsPerEm}", pitch > reach * m.pixelsPerEm)
    }

    @Test
    fun theFirstLineKeepsItsRoomAboveAndASingleLineItsHeight() {
        val m = measure()
        val bounds = TrueTypeGlyphBounds.read(repoRoot.resolve("design/font/hand_regular.ttf"))
        // The tallest mark of a lowercase title (ĥ) fits above the first baseline, inside the box: nothing is cut or reaches the text above.
        val room = m.twoLines.getLineBaseline(0) - m.twoLines.getLineTop(0)
        assertTrue("room $room px for ${bounds.getValue('ĥ'.code).top / 1000f * m.pixelsPerEm}", room >= bounds.getValue('ĥ'.code).top / 1000f * m.pixelsPerEm)
        // One line has the height of the font's line box, not the (shorter) title line height: the box does not shrink around a single line.
        assertTrue("one line ${m.oneLine.size.height} px", m.oneLine.size.height >= m.pixelsPerEm * 1.2f)
        // The last line ends where a single line does: the space below is the same.
        assertEquals(m.oneLine.size.height - m.oneLine.getLineBaseline(0), m.twoLines.getLineBottom(1) - m.twoLines.getLineBaseline(1), 0.5f)
    }
}

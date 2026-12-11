package app.brokoli5191.umweg.feature.navigate

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.FontScale
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.WindowInsets
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.then
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.WindowInsetsCompat
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import kotlin.math.abs
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The panel at the destination. Its content may take half the window, and the system bars' padding
 * below it comes on top: on a small phone at large text, under a wide gesture bar or a 3-button
 * bar, its words show whole. Where they still run out of room (a short window at large text, also
 * on a phone on its side with its 3-button bar at the end), they scroll, and where they are cut
 * they end under a fade, never in a hard cut through their letters; where only a sliver is beyond
 * the edge, the fade takes only the tails of the letters there, not whole letters.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class ArrivedPanelTest {
    @get:Rule
    val compose = createComposeRule()

    /** System bars in dp: a status bar at the top, a navigation bar at the bottom or at the end. */
    private data class Bars(val name: String, val top: Int = 0, val bottom: Int = 0, val right: Int = 0)

    private val gesture16 = Bars("a status bar and a gesture bar of 16 dp", top = 24, bottom = 16)
    private val gesture24 = Bars("a status bar and a gesture bar of 24 dp", top = 24, bottom = 24)
    private val threeButtonsAtTheBottom = Bars("a status bar and a 3-button bar at the bottom", top = 24, bottom = 48)
    private val threeButtonsAtTheEnd = Bars("a status bar and a 3-button bar at the end", top = 24, right = 48)

    private val arrived = NavigateUiState(route = listOf(TestWalk.start, TestWalk.end), destination = TestWalk.end, arrived = true, reachedCount = 4)

    private val actions = object : NavigateActions {
        override fun onEnd() = Unit
        override fun onShowOthersChange(show: Boolean) = Unit
        override fun onFollowChange(follow: Boolean) = Unit
        override fun onStopClick(id: String) = Unit
        override fun onStopDismiss() = Unit
    }

    private val density get() = RuntimeEnvironment.getApplication().resources.displayMetrics.density

    private var window by mutableStateOf(0 to 0)
    private var bars by mutableStateOf(gesture16)
    private var scale by mutableStateOf(1f)
    private var shown = false

    private fun insets(bars: Bars): WindowInsetsCompat {
        fun px(dp: Int) = (dp * density).roundToInt()
        return WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, px(bars.top), 0, 0))
            .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, px(bars.right), px(bars.bottom)))
            .build()
    }

    /** Draws the destination in a window of [widthDp] x [heightDp] under [bars] at [fontScale], its words scrolled to their start. */
    private fun show(widthDp: Int, heightDp: Int, bars: Bars, fontScale: Float) {
        window = widthDp to heightDp
        this.bars = bars
        scale = fontScale
        if (!shown) {
            shown = true
            compose.setContent {
                CompositionLocalProvider(LocalInspectionMode provides true) {
                    DeviceConfigurationOverride(DeviceConfigurationOverride.WindowInsets(insets(this.bars)) then DeviceConfigurationOverride.FontScale(scale)) {
                        // A new panel for each window, so that its words start at their start.
                        key(window, this.bars, scale) {
                            UmwegTheme { Box(Modifier.size(window.first.dp, window.second.dp)) { NavigateScreen(arrived, actions) } }
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    /** The scrolling area of the panel's words. */
    private fun words(): SemanticsNode =
        compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange), useUnmergedTree = true).fetchSemanticsNodes().single()

    /** How far the words scroll, px. */
    private fun beyond(): Float = words().config[SemanticsProperties.VerticalScrollAxisRange].maxValue()

    /** A line of text where it is laid out, px in the root, also where a scrolling area cuts it. */
    private data class Line(val text: String, val top: Float, val baseline: Float, val bottom: Float)

    private fun lines(): List<Line> =
        compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true).fetchSemanticsNodes().flatMap { node ->
            val layouts = mutableListOf<TextLayoutResult>()
            node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
            val layout = layouts.single()
            val y = node.positionInRoot.y
            (0 until layout.lineCount).map { Line(layout.layoutInput.text.text, y + layout.getLineTop(it), y + layout.getLineBaseline(it), y + layout.getLineBottom(it)) }
        }

    /** Asserts that the letters of a line run over [edge] (px in the root) and fill the rows [top] to [bottom] beside it. */
    private fun assertALineRunsOver(edge: Float, top: Float, bottom: Float, case: String) {
        val all = lines()
        assertTrue("$case: no line's letters run over the edge at $edge: $all", all.any { it.top < minOf(edge, top) && maxOf(edge, bottom) < it.baseline })
    }

    /** Asserts that nothing is clearly drawn in the rows [top] to [bottom] (px) of the words' area, at their full width. */
    private fun assertNothingDrawn(area: Rect, top: Float, bottom: Float, case: String) {
        val marks = compose.marks(Rect(area.left, top, area.right, bottom))
        assertTrue("$case: letters are drawn in rows ${top.roundToInt()} to ${bottom.roundToInt()}, at the cut: ${marks.lines}", marks.lines.isEmpty())
    }

    @Test
    @Config(qualifiers = "w891dp-h891dp-xhdpi")
    fun onASmallPhoneAtLargeTextTheWordsShowWholeAboveAWideGestureBarOrA3ButtonBar() {
        for (bars in listOf(gesture24, threeButtonsAtTheBottom)) {
            show(360, 640, bars, 2f)
            val d = density
            val panel = compose.onNode(hasTestTag(BarTag), useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            val cap = (640 * d * BOTTOM_SHARE).roundToInt() + bars.bottom * d
            assertTrue("${bars.name}: the panel is ${panel.height} px high, more than half the window and the bar's ${bars.bottom * d} px", panel.height <= cap + 0.5f)
            assertEquals("${bars.name}: the words scroll by", 0f, beyond(), 0f)
        }
    }

    @Test
    @Config(qualifiers = "w891dp-h891dp-xhdpi")
    fun whereTheWordsAreCutTheyEndUnderAFadeNotInAHardCutThroughTheirLetters() {
        // A 360 x 640 phone on its side, with gesture navigation and with its 3-button bar at the end.
        for (bars in listOf(gesture16, threeButtonsAtTheEnd)) {
            show(640, 360, bars, 2f)
            val d = density
            val beyond = beyond()
            assertTrue("${bars.name}: the words scroll by $beyond px, less than the fade's depth", beyond >= SCROLL_FADE * d)
            val area = words().boundsInRoot
            // At the bottom, above the hairline at the edge.
            assertALineRunsOver(area.bottom, area.bottom - 3 * d, area.bottom - 1 * d, "${bars.name}, at the bottom")
            assertNothingDrawn(area, area.bottom - 3 * d, area.bottom - 1 * d, "${bars.name}, at the bottom")
            // Scrolled to their end, at the top, below the hairline there.
            compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange), useUnmergedTree = true)
                .performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, beyond) }
            compose.waitForIdle()
            assertEquals("${bars.name}: scrolled to the end", beyond, words().config[SemanticsProperties.VerticalScrollAxisRange].value(), 0.5f)
            assertALineRunsOver(area.top, area.top + 1 * d, area.top + 3 * d, "${bars.name}, at the top")
            assertNothingDrawn(area, area.top + 1 * d, area.top + 3 * d, "${bars.name}, at the top")
        }
    }

    @Test
    @Config(qualifiers = "w891dp-h891dp-xhdpi")
    fun aSliverBeyondTheEdgeFadesOnlyTheTailsOfTheLettersThere() {
        // The typical phone on its side at font 2.0: only a sliver of the last line, below its baseline, is beyond the edge.
        show(891, 411, gesture16, 2f)
        val d = density
        val beyond = beyond()
        assertTrue("only a sliver is beyond the edge: $beyond px", beyond > 0f && beyond < 2 * d)
        val stops = RuntimeEnvironment.getApplication().resources.getQuantityString(R.plurals.nav_arrived_stops, 4, 4)
        val area = words().boundsInRoot
        val last = lines().filter { it.text == stops && it.top < area.bottom }.maxBy { it.top }
        assertTrue("the last line's tails run over the edge at ${area.bottom}: $last", last.baseline < area.bottom - 3 * d && area.bottom < last.bottom)
        // Its tails end under the fade, not in a hard cut at the hairline ...
        assertNothingDrawn(area, area.bottom - 3 * d, area.bottom - 1 * d, "the last line's tails")
        // ... and its letters keep their ink down to their baseline: in the rows just above it, the
        // darkest mark is as dark as the text, on the panel's paper, at least nearly.
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
        val left = area.left.roundToInt()
        val right = area.right.roundToInt()
        val paper = (left until right).map { bitmap.getPixel(it, (area.top + d).roundToInt()) }.groupingBy { it }.eachCount().maxBy { it.value }.key
        val ink = compose.onNodeWithText(stops, useUnmergedTree = true).textColor().compositeOver(Color(paper)).toArgb()
        fun apart(a: Int, b: Int) = maxOf(abs((a shr 16 and 255) - (b shr 16 and 255)), abs((a shr 8 and 255) - (b shr 8 and 255)), abs((a and 255) - (b and 255)))
        val full = apart(ink, paper)
        val rows = (last.baseline - 3 * d).roundToInt() until last.baseline.roundToInt()
        val darkest = rows.maxOf { y -> (left until right).maxOf { x -> apart(bitmap.getPixel(x, y), paper) } }
        assertTrue("the last line's letters fade above its baseline, ${area.bottom - last.baseline} px above the edge: their darkest mark there is $darkest of $full apart from the paper", darkest >= 0.9f * full)
    }

    private companion object {
        /** As BottomShare: the share of the window the panel's content may take. */
        const val BOTTOM_SHARE = 0.5f

        /** As ScrollEdgeFade, dp: how far in at most the edge of a cut-off area fades. */
        const val SCROLL_FADE = 24f
    }
}

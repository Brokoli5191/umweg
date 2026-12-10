package app.brokoli5191.umweg.core.design.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.brokoli5191.umweg.core.design.TextMarks
import app.brokoli5191.umweg.core.design.component.InkSlider
import app.brokoli5191.umweg.core.design.component.InkSliderDefaults
import app.brokoli5191.umweg.core.design.map.MapAttribution
import app.brokoli5191.umweg.core.design.marks
import app.brokoli5191.umweg.core.design.stop.StopDetails
import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.poi.Attribution
import app.brokoli5191.umweg.core.wander.poi.Category
import app.brokoli5191.umweg.core.wander.poi.Poi
import app.brokoli5191.umweg.core.wander.poi.SourceKind
import app.brokoli5191.umweg.core.wander.poi.Text as PoiText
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
 * Every paragraph runs in the direction of its own text, and the app's texts stand at the
 * layout's start edge (TextEdges.kt), read from the pictures drawn. Right to left, an English
 * line laid out right to left (as before 1.2.0) was cut into runs: "ft 390", ".Turn left", and a
 * line only as wide as it measured left to right wrapped ("Turn" / ".left"). Left to right, a
 * Hebrew sentence was laid out left to right, its full stop at the right.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
class TextDirectionTest {
    @get:Rule
    val compose = createComposeRule()

    private var direction by mutableStateOf(LayoutDirection.Ltr)

    private val density get() = RuntimeEnvironment.getApplication().resources.displayMetrics.density

    /** A letter's side bearing at most, px: how far a line's marks may stay from its edge. */
    private val bearing get() = (2 * density).roundToInt()

    private enum class Role { HeadlineSmall, LabelLarge, BodyLarge }

    @Composable
    private fun Role.style(): TextStyle = when (this) {
        Role.HeadlineSmall -> MaterialTheme.typography.headlineSmall
        Role.LabelLarge -> MaterialTheme.typography.labelLarge
        Role.BodyLarge -> MaterialTheme.typography.bodyLarge
    }

    /** Draws [content] on paper in [direction], anew when it changes, as a phone does when its language changes. */
    private fun show(content: @Composable () -> Unit) {
        compose.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                key(direction) {
                    CompositionLocalProvider(LocalLayoutDirection provides direction) {
                        UmwegTheme(Palette.Light) { Column(Modifier.fillMaxSize().background(UmwegTheme.colors.paper)) { content() } }
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    /** What [read] finds with the screen drawn left to right, and then right to left. */
    private fun <T> bothWays(read: () -> T): Map<LayoutDirection, T> =
        LayoutDirection.entries.associateWith {
            direction = it
            compose.waitForIdle()
            read()
        }

    private fun bounds(text: String): Rect = compose.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    private fun tagged(tag: String): Rect = compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    @Test
    fun rightToLeftAnEnglishLineIsDrawnAsLeftToRightAtTheRightEdge() {
        val lines = listOf("390 ft" to Role.HeadlineSmall, "+18 min" to Role.LabelLarge, "Turn left." to Role.BodyLarge)
        show { for ((text, role) in lines) Text(text, Modifier.fillMaxWidth(), style = role.style()) }
        val drawn = bothWays { lines.associate { (text, _) -> text to compose.marks(bounds(text)) } }
        for ((text, _) in lines) {
            val ltr = drawn.getValue(LayoutDirection.Ltr).getValue(text)
            val rtl = drawn.getValue(LayoutDirection.Rtl).getValue(text)
            assertEquals("\"$text\" left to right: lines", 1, ltr.lines.size)
            assertEquals("\"$text\" right to left: lines", 1, rtl.lines.size)
            // Cut into runs, the words swap places ("ft 390"), or a final "." moves to the other
            // end (".Turn left"), and the halves' widths change.
            val l = ltr.halves(ltr.lines.single())
            val r = rtl.halves(rtl.lines.single())
            assertTrue(
                "\"$text\" right to left: its two words, widths in px from the left, $r, as left to right, $l",
                abs(l.first - r.first) <= 2 && abs(l.second - r.second) <= 2,
            )
            val ltrExtent = ltr.extent(ltr.lines.single())
            val rtlExtent = rtl.extent(rtl.lines.single())
            assertTrue("\"$text\" left to right starts at the left edge: marks at $ltrExtent px", ltrExtent.first <= bearing)
            assertTrue("\"$text\" right to left ends at the right edge: marks at $rtlExtent px of ${rtl.width}", rtl.width - 1 - rtlExtent.last <= bearing)
        }
    }

    @Test
    fun rightToLeftALineAsWideAsItMeasuresStaysOneLine() {
        // Each laid out only as wide as it measures, as one run with the hand font's kerning
        // ("t.", "V."): split into runs, it no longer fits.
        val lines = listOf("Turn left.", "Walk east.", "FOSSGIS e.V.")
        show { for (text in lines) Text(text, style = MaterialTheme.typography.bodyLarge) }
        val drawn = bothWays { lines.associateWith { compose.marks(bounds(it)).lines.size to bounds(it).height / density } }
        for (text in lines) {
            assertEquals("\"$text\": lines and height in dp right to left, as left to right", drawn.getValue(LayoutDirection.Ltr).getValue(text), drawn.getValue(LayoutDirection.Rtl).getValue(text))
            assertEquals("\"$text\" right to left: lines", 1, drawn.getValue(LayoutDirection.Rtl).getValue(text).first)
        }
    }

    @Test
    fun leftToRightAHebrewSentenceRunsRightToLeft() {
        val sentence = "כאן עמד בית כנסת."
        show {
            // The type role: at the layout's start. A data paragraph that asks for it (a place's description): at its own.
            Text(sentence, Modifier.fillMaxWidth().testTag("role"), style = MaterialTheme.typography.bodyLarge)
            Text(sentence, Modifier.fillMaxWidth().testTag("own start"), style = MaterialTheme.typography.bodyLarge.copy(textAlign = TextAlign.Start))
        }
        for (tag in listOf("role", "own start")) {
            val marks = compose.marks(tagged(tag))
            val line = marks.lines.single()
            assertTrue("$tag: the full stop is the sentence's first mark from the left, its end", marks.isStop(marks.pieces(line).first(), line))
            val extent = marks.extent(line)
            if (tag == "role") {
                assertTrue("$tag: at the layout's start, the left edge: marks at $extent px", extent.first <= bearing)
            } else {
                assertTrue("$tag: at its own start, the right edge: marks at $extent px of ${marks.width}", marks.width - 1 - extent.last <= bearing)
            }
        }
    }

    /**
     * A place's description stands at the start of its own direction, in a paragraph of several
     * lines and in one of a single line alike: a line's box is only as wide as its text, and
     * would stand at the layout's start if the text did not fill the sheet's width.
     */
    @Test
    fun aPlacesDescriptionStandsAtTheStartOfItsOwnDirection() {
        // The two halves of the plaque in the gallery (OpenStreetMap node 9233234967, © OpenStreetMap contributors, ODbL),
        // each with a line of its own script.
        val hebrew = "כאן עמד בית כנסת שנבנה בשנת 1900 נהרס כליל הבדולה, מיז בחשון תרצ\"ט."
        val german = "Hier stand eine um 1900 nach Plänen des Architekten Jakob Gartner erbaute Synagoge, zerstört in der Reichskristallnacht am 10. November 1938."
        class Script(val name: String, val long: String, val line: String, val start: String)
        val scripts = listOf(Script("Hebrew", hebrew, "כאן עמד בית כנסת.", "right"), Script("German", german, "Hier stand eine Synagoge.", "left"))
        var shown by mutableStateOf(scripts.first())
        show {
            for (text in listOf(shown.long, shown.line)) {
                StopDetails(Poi("osm:node/1", Category.Historic, LatLon(48.2, 16.37), Attribution(SourceKind.OpenStreetMap), name = "Gedenktafel", text = PoiText(text, inscription = true)))
            }
        }
        // Each paragraph's rows across the whole window, so that its marks are counted from the window's left edge.
        fun rows(text: String): TextMarks {
            val node = bounds(text)
            return compose.marks(Rect(0f, node.top, compose.onRoot().fetchSemanticsNode().boundsInRoot.right, node.bottom))
        }
        val astray = mutableListOf<String>()
        for (script in scripts) {
            shown = script
            val drawn = bothWays { rows(script.long) to rows(script.line) }
            for ((direction, both) in drawn) {
                val (long, line) = both
                val name = "${script.name}, $direction"
                assertTrue("$name: the paragraph takes more than one line", long.lines.size > 1)
                assertEquals("$name: the edge the paragraph's lines keep to", script.start, long.flushEdge())
                assertEquals("$name: the line takes one line", 1, line.lines.size)
                val extent = line.extent(line.lines.single())
                // Only a line well short of the paragraph's lines shows which edge it keeps to.
                val lineWidth = extent.last - extent.first + 1
                val widest = long.lines.maxOf { long.extent(it).let { e -> e.last - e.first + 1 } }
                assertTrue("$name: the line, $lineWidth px, is well short of the paragraph's widest line, $widest px", widest - lineWidth > 100)
                val (edge, paragraphEdge) = if (script.start == "left") {
                    extent.first to long.lines.minOf { long.extent(it).first }
                } else {
                    extent.last to long.lines.maxOf { long.extent(it).last }
                }
                if (abs(edge - paragraphEdge) > 3) {
                    astray += "$name: the line's ${script.start} end at $edge px, the paragraph's lines' ${script.start} edge at $paragraphEdge px from the window's left"
                }
            }
            // Right to left, the Hebrew sentence ends at the left of its last line.
            if (script.start == "right") {
                for ((direction, both) in drawn) {
                    val marks = both.first
                    val last = marks.lines.last()
                    assertTrue("${script.name}, $direction: the full stop is the first mark from the left on the last line", marks.isStop(marks.pieces(last).first(), last))
                }
            }
        }
        assertEquals("lines that do not keep to the edge of their script's paragraph", emptyList<String>(), astray)
    }

    @Test
    fun aLongEndLabelOfTheSliderWrapsAtTheLayoutsEnd() {
        show {
            InkSlider(
                stops = listOf(0f, 0.5f, 1f),
                selectedStop = 1,
                onSelectedStopChange = {},
                contentDescription = "Detour",
                startLabel = "",
                endLabel = "the long way round, past everything there is to see",
                stopLabel = { "+$it" },
                modifier = Modifier.width(240.dp).testTag("slider"),
            )
        }
        val drawn = bothWays {
            val slider = tagged("slider")
            // The labels are under the track.
            compose.marks(slider.copy(top = slider.top + InkSliderDefaults.Height.value * density))
        }
        assertTrue("the end label takes more than one line", drawn.getValue(LayoutDirection.Ltr).lines.size > 1)
        assertEquals("left to right, the end label keeps to the right", "right", drawn.getValue(LayoutDirection.Ltr).flushEdge())
        assertEquals("right to left, the end label keeps to the left", "left", drawn.getValue(LayoutDirection.Rtl).flushEdge())
    }

    @Test
    fun theMapsCreditsKeepToTheLayoutsStart() {
        show { Box(Modifier.width(150.dp)) { MapAttribution("OpenMapTiles © OpenStreetMap contributors", Modifier.testTag("credits")) } }
        // Inside its padding: its rounded backdrop's corners show what is behind it.
        val drawn = bothWays { compose.marks(tagged("credits").let { it.copy(left = it.left + 4 * density, top = it.top + 2 * density, right = it.right - 4 * density, bottom = it.bottom - 2 * density) }) }
        assertTrue("the credits take more than one line", drawn.getValue(LayoutDirection.Ltr).lines.size > 1)
        assertEquals("left to right, the credits keep to the left", "left", drawn.getValue(LayoutDirection.Ltr).flushEdge())
        assertEquals("right to left, the credits keep to the right", "right", drawn.getValue(LayoutDirection.Rtl).flushEdge())
    }
}

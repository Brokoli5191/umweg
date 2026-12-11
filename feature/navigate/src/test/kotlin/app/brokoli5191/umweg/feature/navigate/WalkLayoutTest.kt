package app.brokoli5191.umweg.feature.navigate

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import app.brokoli5191.umweg.core.data.location.Fix
import app.brokoli5191.umweg.core.design.format.Formats
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import app.brokoli5191.umweg.core.wander.nav.UpcomingManeuver
import app.brokoli5191.umweg.core.wander.poi.Attribution
import app.brokoli5191.umweg.core.wander.poi.Category
import app.brokoli5191.umweg.core.wander.poi.Poi
import app.brokoli5191.umweg.core.wander.poi.SourceKind
import app.brokoli5191.umweg.core.wander.route.Maneuver
import app.brokoli5191.umweg.core.wander.route.ManeuverKind
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import app.brokoli5191.umweg.core.design.R as DesignR

/**
 * The walk screen at large text and on a phone on its side: the bottom bar never cuts, splits or
 * hyphenates a value, and the bar and the map keep their room under a tall passing card.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class WalkLayoutTest {
    @get:Rule
    val compose = createComposeRule()

    private val turn = Maneuver(ManeuverKind.Left, "Turn left.", 100.0, 80.0, pathIndex = 1)

    private fun walking(minutes: Int, extra: ExtraTime) = NavigateUiState(
        route = listOf(TestWalk.start, TestWalk.end),
        destination = TestWalk.end,
        position = Fix(TestWalk.start, bearing = 0f, accuracyMeters = 5f),
        next = UpcomingManeuver(index = 1, maneuver = turn, distanceMeters = 120.0),
        remainingMeters = 3_080.0,
        remainingSeconds = minutes * 60.0,
        arrivalMillis = 1_780_324_500_000L,
        extra = extra,
    )

    private val actions = object : NavigateActions {
        override fun onEnd() = Unit
        override fun onShowOthersChange(show: Boolean) = Unit
        override fun onFollowChange(follow: Boolean) = Unit
        override fun onStopClick(id: String) = Unit
        override fun onStopDismiss() = Unit
    }

    private val current = mutableStateOf(NavigateUiState())

    /** Draws [state] in a window of the given size; a second call shows another state in the same one. */
    private fun show(state: NavigateUiState, widthDp: Int, heightDp: Int, fontScale: Float) {
        if (current.value == NavigateUiState()) {
            RuntimeEnvironment.setFontScale(fontScale)
            current.value = state
            compose.setContent {
                CompositionLocalProvider(LocalInspectionMode provides true) {
                    UmwegTheme { Box(Modifier.size(widthDp.dp, heightDp.dp)) { NavigateScreen(current.value, actions) } }
                }
            }
        } else {
            current.value = state
        }
        compose.waitForIdle()
        assertMapButtonKeepsItsTarget()
    }

    /** In every case the toggle for the other places keeps a whole 48 x 48 dp target (the density is 1). */
    private fun assertMapButtonKeepsItsTarget() {
        val toggles = compose.onAllNodesWithContentDescription("Other places", useUnmergedTree = true).fetchSemanticsNodes()
        // At the destination the map has no buttons.
        for (toggle in toggles) {
            val b = toggle.boundsInRoot
            assertTrue("the toggle is ${b.width} x ${b.height} dp, under 48 x 48", b.width >= 48f - 0.5f && b.height >= 48f - 0.5f)
        }
    }

    private fun layouts(): List<Pair<String, TextLayoutResult>> =
        compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true)
            .fetchSemanticsNodes()
            .map { node ->
                val result = mutableListOf<TextLayoutResult>()
                node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(result)
                node.config[SemanticsProperties.Text].joinToString("") { it.text } to result.single()
            }

    /** The texts of the bar: those under the middle of the window, where the banner does not reach. */
    private fun barTexts(heightDp: Int, density: Float = 1f) = compose.onAllNodes(
        SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true,
    ).fetchSemanticsNodes().filter { it.boundsInRoot.top > heightDp * density / 2 }
        .map { it.config[SemanticsProperties.Text].joinToString("") { text -> text.text } }

    private fun assertNothingCut(heightDp: Int) {
        val inBar = barTexts(heightDp).toSet()
        assertTrue("the bar has texts", inBar.size >= 3)
        for ((text, layout) in layouts().filter { it.first in inBar }) {
            // (didOverflowWidth is not used: it also says "wider than the text needs" for a paragraph laid out wide.)
            assertFalse("'$text' is cut at the bottom", layout.didOverflowHeight)
            for (line in 0 until layout.lineCount) {
                assertFalse("'$text' line $line is cut", layout.isLineEllipsized(line))
                assertTrue("'$text' line $line is wider than its box", layout.getLineRight(line) <= layout.size.width + 1f)
                val end = layout.getLineEnd(line)
                if (end < text.length) {
                    val last = text[end - 1]
                    val next = text[end]
                    assertFalse("'$text' breaks inside a word at $end", last.isLetterOrDigit() && next.isLetterOrDigit())
                    assertFalse("'$text' breaks after a hyphen at $end", last == '-' || last == '‐')
                }
            }
        }
    }

    private fun assertWhole(duration: String) {
        val layout = layouts().single { it.first == duration }.second
        assertEquals("'$duration' is on one line", 1, layout.lineCount)
        assertFalse(layout.didOverflowHeight)
        assertFalse(layout.isLineEllipsized(0))
    }

    private fun checkAt2(locale: Locale) {
        for (minutes in listOf(41, 105)) {
            for (extra in listOf(ExtraTime.Left(372.0), ExtraTime.Direct, ExtraTime.Done)) {
                val state = walking(minutes, extra)
                show(state, 360, 640, 2f)
                assertNothingCut(640)
                assertWhole(Formats.duration(state.remainingSeconds, locale))
            }
        }
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp")
    fun inEnglishAtLargeTextNoValueIsCutOrSplit() = checkAt2(Locale.ENGLISH)

    @Test
    @Config(qualifiers = "de-w360dp-h640dp")
    fun inGermanAtLargeTextNoValueIsCutOrSplit() = checkAt2(Locale.GERMAN)

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun atNormalTextTheExtraTimeIsBesideTheTimeLeft() {
        val state = walking(41, ExtraTime.Left(372.0))
        show(state, 411, 891, 1f)
        val time = compose.onNodeWithText(Formats.duration(state.remainingSeconds, Locale.ENGLISH), useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val extra = compose.onNodeWithText("+" + Formats.duration(372.0, Locale.ENGLISH), useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertTrue("the extra time starts after the time left ends", extra.left >= time.right)
        assertTrue("on the same line", extra.top < time.bottom && extra.bottom > time.top)
    }

    private val name = "Denkmal für die Gefallenen der Gemeinde Oberhaching-Deisenhofen"

    private fun stop() = Poi("p", Category.Historic, TestWalk.start, Attribution(SourceKind.OpenStreetMap), name = name)

    /**
     * The passing stop's title shows at least one whole line, inside the window and above the
     * bar, and the card still says what it is, shown or not.
     */
    private fun assertTitleReadable(heightDp: Int, timeLeft: String) {
        val title = compose.onNodeWithText(name.lowercase(), useUnmergedTree = true).fetchSemanticsNode()
        val layout = layouts().single { it.first == name.lowercase() }.second
        // A long title ends in an ellipsis; the lines it shows are whole.
        assertTrue("the title has a line", layout.lineCount >= 1)
        assertTrue("the title's lines fit its box", layout.multiParagraph.height <= layout.size.height + 0.5f)
        val time = compose.onNodeWithText(timeLeft, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertTrue("the title is above the bar: ${title.boundsInRoot.bottom} > ${time.top}", title.boundsInRoot.bottom <= time.top)
        assertTrue("the title is inside the window", title.boundsInRoot.top >= 0f && title.boundsInRoot.bottom <= heightDp)
        // What the card leaves out at large text it still says, as one text.
        val label = RuntimeEnvironment.getApplication().getString(R.string.nav_passing)
        val separator = RuntimeEnvironment.getApplication().getString(DesignR.string.parts_separator)
        val said = compose.onNode(hasText(label, substring = true)).fetchSemanticsNode().config[SemanticsProperties.Text].single().text.split(separator)
        assertEquals("the label, the title and the category: $said", 3, said.size)
        assertEquals(label, said[0])
        assertEquals(name, said[1])
    }

    private fun checkPassingAt2(locale: Locale) {
        val state = walking(41, ExtraTime.Left(372.0)).copy(passing = stop())
        show(state, 360, 640, 2f)
        assertTitleReadable(640, Formats.duration(state.remainingSeconds, locale))
        assertWhole(Formats.duration(state.remainingSeconds, locale))
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp")
    fun inEnglishOnASmallPhoneAtLargeTextThePassingTitleStaysReadable() = checkPassingAt2(Locale.ENGLISH)

    @Test
    @Config(qualifiers = "de-w360dp-h640dp")
    fun inGermanOnASmallPhoneAtLargeTextThePassingTitleStaysReadable() = checkPassingAt2(Locale.GERMAN)

    @Test
    @Config(qualifiers = "w891dp-h411dp")
    fun onItsSideAtLargeTextTheBarIsWholeTheTitleReadableAndTheMapKeepsItsRoom() {
        val state = walking(41, ExtraTime.Left(372.0)).copy(passing = stop())
        show(state, 891, 411, 2f)
        // The line's text and, in the unmerged tree, its parts: the lowest is the second line.
        val arrival = compose.onAllNodes(SemanticsMatcher("the arrival line") { node ->
            node.config.getOrNull(SemanticsProperties.Text)?.any { it.text.contains("arrive") } == true
        }, useUnmergedTree = true).fetchSemanticsNodes().maxByOrNull { it.boundsInRoot.bottom }!!.boundsInRoot
        val end = compose.onNodeWithContentDescription("End walk", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertTrue("the end button is inside the window: ${end.bottom}", end.bottom <= 411f)
        assertTrue("the bar's second line is inside the window: ${arrival.bottom}", arrival.bottom <= 411f)
        assertTitleReadable(411, Formats.duration(state.remainingSeconds, Locale.ENGLISH))
        assertMapKeepsItsRoom(411f, cardShown = true)
    }

    /**
     * The map's room lies between the banner's bottom and the top of the card, which sits on the
     * bar, and holds the map's buttons. The card and the bar take at most half the window, so
     * without a passing card the room is at least the other half less the banner; the card keeps
     * its least even beyond that cap, and the room gives way to it.
     */
    private fun assertMapKeepsItsRoom(windowPx: Float, cardShown: Boolean) {
        val banner = compose.onNodeWithTag(BannerTag).fetchSemanticsNode().boundsInRoot
        val room = compose.onNodeWithTag(MapRoomTag).fetchSemanticsNode().boundsInRoot
        // The card's place where a card shows; without one nothing is placed there, and the room ends at the bar.
        val card = compose.onNodeWithTag(PassingTag).fetchSemanticsNode().takeIf { it.layoutInfo.isPlaced }
        val bar = compose.onNodeWithTag(BarTag).fetchSemanticsNode().boundsInRoot
        assertEquals("a card shows", cardShown, card != null)
        val cardTop = card?.positionInRoot?.y ?: bar.top
        assertEquals("the room starts at the banner's bottom", banner.bottom, room.top, 1f)
        assertEquals("the room ends at the card's top", cardTop, room.bottom, 1f)
        if (card != null) assertEquals("the card sits on the bar", bar.top, cardTop + card.size.height, 1f)
        assertTrue("the bar is inside the window: ${bar.bottom}", bar.bottom <= windowPx + 1f)
        val eye = compose.onNodeWithContentDescription("Other places", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertTrue("the map's button lies in its room", eye.top >= room.top - 1f && eye.bottom <= room.bottom + 1f)
        assertTrue("the room ${room.height} holds a button ${eye.height}", room.height >= eye.height)
        // The map is what lies above the card and the bar: the buttons end 12 dp above them.
        assertTrue("the map keeps room: it ends at ${eye.bottom + 12}", eye.bottom + 12 >= windowPx * 0.45f)
        if (!cardShown) {
            val guaranteed = windowPx * 0.5f - banner.height
            assertTrue("the room ${room.height} is at least $guaranteed", room.height >= guaranteed - 1f)
        }
    }

    @Test
    @Config(qualifiers = "w891dp-h411dp")
    fun onItsSideAtLargeTextUnderACardBothMapButtonsKeepTheirTargetsBesideEachOther() {
        show(walking(41, ExtraTime.Left(372.0)).copy(passing = stop(), following = false), 891, 411, 2f)
        assertMapKeepsItsRoom(411f, cardShown = true)
        val room = compose.onNodeWithTag(MapRoomTag).fetchSemanticsNode().boundsInRoot
        val eye = compose.onNodeWithContentDescription("Other places", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val recenter = compose.onNodeWithContentDescription("Back to your location", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertTrue("recenter is ${recenter.width} x ${recenter.height}", recenter.width >= 47.5f && recenter.height >= 47.5f)
        assertTrue("recenter lies in the room", recenter.top >= room.top - 1f && recenter.bottom <= room.bottom + 1f)
        assertTrue("the buttons do not overlap: ${recenter.right} ${eye.left}", recenter.right <= eye.left)
    }

    @Test
    @Config(qualifiers = "w891dp-h411dp")
    fun onItsSideAtLargeTextWithoutACardTheMapKeepsAtLeastHalfTheWindowLessTheBanner() {
        show(walking(41, ExtraTime.Left(372.0)), 891, 411, 2f)
        assertMapKeepsItsRoom(411f, cardShown = false)
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp")
    fun theBannerDistanceAndTheBarNumbersAskForTabularFigures() {
        val state = walking(41, ExtraTime.Left(372.0))
        show(state, 360, 640, 1f)
        val locale = Locale.ENGLISH
        val units = app.brokoli5191.umweg.core.design.format.UnitSystem.forDevice(locale, locale)
        val shown = layouts()
        fun features(text: String) = shown.single { it.first == text }.second.layoutInput.style.fontFeatureSettings
        assertEquals("tnum", features(Formats.distance(120.0, locale, units)))
        assertEquals("tnum", features(Formats.duration(state.remainingSeconds, locale)))
        assertEquals("tnum", features(Formats.distance(state.remainingMeters, locale, units)))
        assertEquals("tnum", features("+" + Formats.duration(372.0, locale)))
    }

    @Test
    @Config(qualifiers = "de-w360dp-h640dp")
    fun theBannerStatusIsNotHyphenatedAtNormalOrLargeText() {
        val waiting = walking(41, ExtraTime.Direct).copy(next = null, rerouting = true)
        for (scale in listOf(1f, 2f)) {
            show(waiting, 360, 640, scale)
            val message = RuntimeEnvironment.getApplication().getString(R.string.nav_rerouting)
            val layout = layouts().single { it.first == message }.second
            assertEquals(androidx.compose.ui.text.style.Hyphens.None, layout.layoutInput.style.hyphens)
            for (line in 0 until layout.lineCount - 1) {
                val end = layout.getLineEnd(line)
                assertFalse("'$message' breaks inside a word at $end", message[end - 1].isLetter() && message[end].isLetter())
            }
        }
    }

    @Test
    @Config(qualifiers = "de-w360dp-h640dp")
    fun atTheDestinationAtLargeTextTheButtonKeepsItsSize() {
        show(walking(0, ExtraTime.Done).copy(arrived = true, reachedCount = 7), 360, 640, 2f)
        val done = RuntimeEnvironment.getApplication().getString(R.string.nav_done)
        val button = compose.onNodeWithText(done).fetchSemanticsNode().boundsInRoot
        assertTrue("the button is inside the window: ${button.bottom}", button.bottom <= 640f)
        assertTrue("the button keeps its height: ${button.height}", button.height >= 48f)
        val layout = layouts().single { it.first == done }.second
        assertFalse("'$done' is cut", layout.didOverflowHeight)
        assertTrue("'$done' lies inside the button", compose.onNodeWithText(done, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.bottom <= button.bottom)
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp")
    fun theRailSaysHowManyPlacesWerePassedNotAPercentage() {
        val rail = listOf(
            RailStop(TestWalk.fountain, 0.3f, reached = true),
            RailStop(TestWalk.statue, 0.6f, reached = false),
            RailStop(TestWalk.bench, 0.8f, reached = false),
        )
        show(walking(41, ExtraTime.Direct).copy(stops = rail, walked = 0.37f), 360, 640, 1f)
        fun state() = compose.onNodeWithContentDescription("Progress of the walk", useUnmergedTree = true).fetchSemanticsNode().config
        assertEquals("1 of 3 places passed", state()[SemanticsProperties.StateDescription])
        assertEquals(null, state().getOrNull(SemanticsProperties.ProgressBarRangeInfo))
        // A step on the way changes nothing it says.
        show(walking(41, ExtraTime.Direct).copy(stops = rail, walked = 0.38f), 360, 640, 1f)
        assertEquals("1 of 3 places passed", state()[SemanticsProperties.StateDescription])
    }
}

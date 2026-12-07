package app.brokoli5191.umweg.feature.navigate

import android.Manifest
import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.umweg.core.data.location.LocationReadiness
import app.brokoli5191.umweg.core.data.walk.Walk
import app.brokoli5191.umweg.core.design.theme.Palette
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The start of a walk through the real dialogs of [rememberWalkStarter]. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WalkStarterTest {
    @get:Rule
    val compose = createComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val location = FakeLocationSource()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private val session = NavigationSession(location, FakeRouter(), FakeVisits(), scope, elapsedMillis = { 0L })
    private val walk: Walk = TestWalk.walk()
    private lateinit var starter: (Walk) -> Unit
    private var palette by mutableStateOf(Palette.Light)

    @Before
    fun setUp() {
        shadowOf(context as Application).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        compose.setContent {
            UmwegTheme(palette) {
                starter = rememberWalkStarter(session)
            }
        }
    }

    @After
    fun tearDown() {
        scope.cancel()
    }

    private fun text(id: Int) = context.getString(id)

    /** Buttons write their text in lower case. */
    private fun button(id: Int) = compose.onNodeWithText(text(id).lowercase())

    private fun start() {
        compose.runOnUiThread { starter(walk) }
        compose.waitForIdle()
    }

    private fun notificationsAsked() {
        context.getSharedPreferences("navigation", Context.MODE_PRIVATE).edit().putBoolean("notifications_asked", true).commit()
    }

    private fun assertNoWalk() {
        assertEquals(NavigationState.Idle, session.state.value)
        assertNull(session.pendingStart)
    }

    @Test
    fun withLocationSwitchedOffTheWalkDoesNotStartAndALineSaysWhy() {
        notificationsAsked()
        location.readiness = LocationReadiness.LocationOff
        start()

        compose.onNodeWithText(text(R.string.nav_needs_location_on)).assertIsDisplayed()
        assertNoWalk()

        button(R.string.nav_not_now).performClick()
        compose.waitForIdle()
        compose.onNodeWithText(text(R.string.nav_needs_location_on)).assertDoesNotExist()
        assertNoWalk()
    }

    @Test
    fun withoutPlayServicesTheWalkDoesNotStartAndOkClosesTheLine() {
        notificationsAsked()
        location.readiness = LocationReadiness.NoPlayServices
        start()

        compose.onNodeWithText(text(R.string.nav_needs_play_services)).assertIsDisplayed()
        assertNoWalk()

        button(R.string.nav_ok).performClick()
        compose.waitForIdle()
        compose.onNodeWithText(text(R.string.nav_needs_play_services)).assertDoesNotExist()
        assertNoWalk()
    }

    @Test
    fun withPositionsAvailableTheWalkStartsAndItsServiceIsStarted() {
        notificationsAsked()
        start()

        val walking = session.state.value as? NavigationState.Walking ?: throw AssertionError("not walking: ${session.state.value}")
        assertEquals(walk, walking.walk)
        assertNull(session.pendingStart)
        compose.onNodeWithText(text(R.string.nav_needs_location_on)).assertDoesNotExist()
        val service = shadowOf(context as Application).nextStartedService
        assertEquals(NavigationService::class.java.name, service?.component?.className)
    }

    @Test
    fun locationSwitchedOffWhileTheNotificationsQuestionIsOpenStopsTheWalkFromStarting() {
        // The first walk: notifications are asked for, after a line on what for.
        start()
        compose.onNodeWithText(text(R.string.nav_ask_notifications)).assertIsDisplayed()
        assertEquals(walk, session.pendingStart)
        assertNoWalkYet()

        location.readiness = LocationReadiness.LocationOff
        button(R.string.nav_not_now).performClick()
        compose.waitForIdle()

        compose.onNodeWithText(text(R.string.nav_needs_location_on)).assertIsDisplayed()
        assertNoWalk()
        assertTrue(shadowOf(context as Application).nextStartedService == null)
    }

    @Test
    fun theTextOfADialogScrollsSoALongOneIsNotCutAtALargeFont() {
        notificationsAsked()
        location.readiness = LocationReadiness.NoPlayServices
        start()

        compose.onNodeWithText(text(R.string.nav_needs_play_services))
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
    }

    @Test
    fun aLineThatSaysWhyTheWalkCannotStartIsInRedInkInEveryAppearance() {
        notificationsAsked()
        val refusals = listOf(
            Triple(LocationReadiness.LocationOff, R.string.nav_needs_location_on, R.string.nav_not_now),
            Triple(LocationReadiness.NoPlayServices, R.string.nav_needs_play_services, R.string.nav_ok),
        )
        for ((readiness, line, close) in refusals) {
            location.readiness = readiness
            start()
            for (look in Palette.entries) {
                palette = look
                compose.waitForIdle()
                assertEquals("${text(line)} ($look)", look.colors.error, compose.onNodeWithText(text(line)).textColor())
            }
            button(close).performClick()
            compose.waitForIdle()
        }
    }

    @Test
    fun theQuestionAboutNotificationsIsInInk() {
        start()
        for (look in Palette.entries) {
            palette = look
            compose.waitForIdle()
            assertEquals(look.toString(), look.colors.ink, compose.onNodeWithText(text(R.string.nav_ask_notifications)).textColor())
        }
    }

    private fun assertNoWalkYet() = assertEquals(NavigationState.Idle, session.state.value)
}

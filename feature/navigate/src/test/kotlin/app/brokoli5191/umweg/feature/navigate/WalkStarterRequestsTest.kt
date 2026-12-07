package app.brokoli5191.umweg.feature.navigate

import android.Manifest
import android.app.Application
import android.content.Context
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.core.app.ActivityOptionsCompat
import androidx.test.core.app.ApplicationProvider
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
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * Two quick taps on start, or on "continue", while a permission question is open. The system
 * (Activity.requestPermissions) answers the second request at once with nothing, and the walk
 * would be decided on that before the real answer comes: [PhoneRegistry] does the same.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WalkStarterRequestsTest {
    @get:Rule
    val compose = createComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val registry = PhoneRegistry()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private val session = NavigationSession(FakeLocationSource(), FakeRouter(), FakeVisits(), scope, elapsedMillis = { 0L })
    private val walk: Walk = TestWalk.walk()
    private lateinit var starter: (Walk) -> Unit
    private var palette by mutableStateOf(Palette.Light)

    private fun show() {
        compose.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides registry.owner) {
                UmwegTheme(palette) {
                    starter = rememberWalkStarter(session)
                }
            }
        }
    }

    @After
    fun tearDown() {
        scope.cancel()
    }

    private fun start() {
        compose.runOnUiThread { starter(walk) }
        compose.waitForIdle()
    }

    private fun answer(output: Any) {
        compose.runOnUiThread { registry.answer(output) }
        compose.waitForIdle()
    }

    private fun assertWalking() {
        val walking = session.state.value as? NavigationState.Walking ?: throw AssertionError("not walking: ${session.state.value}")
        assertEquals(walk, walking.walk)
        assertNull(session.pendingStart)
    }

    private fun markNotificationsAsked() {
        context.getSharedPreferences("navigation", Context.MODE_PRIVATE).edit().putBoolean("notifications_asked", true).commit()
    }

    private val granted = mapOf(Manifest.permission.ACCESS_FINE_LOCATION to true, Manifest.permission.ACCESS_COARSE_LOCATION to true)

    @Test
    fun twoTapsOnStartAskForLocationOnceAndTheAnswerStartsTheWalk() {
        markNotificationsAsked()
        show()
        start()
        start()
        assertEquals(1, registry.launches)

        answer(granted)

        assertWalking()
        compose.onNodeWithText(context.getString(R.string.nav_needs_precise_location)).assertDoesNotExist()
    }

    @Test
    fun aRefusedLocationQuestionShowsTheLineAndStartAsksAgain() {
        markNotificationsAsked()
        show()
        start()
        // A single cancellation also arrives as an empty answer.
        answer(emptyMap<String, Boolean>())

        compose.onNodeWithText(context.getString(R.string.nav_needs_precise_location)).assertIsDisplayed()
        // It says why the walk cannot start: a failure, in red ink, in every appearance.
        for (look in Palette.entries) {
            palette = look
            compose.waitForIdle()
            assertEquals("$look", look.colors.error, compose.onNodeWithText(context.getString(R.string.nav_needs_precise_location)).textColor())
        }
        assertEquals(NavigationState.Idle, session.state.value)

        start()
        assertEquals(2, registry.launches)
    }

    @Test
    fun twoTapsOnContinueAskForNotificationsOnceAndTheAnswerStartsTheWalk() {
        shadowOf(context as Application).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        show()
        start()
        compose.onNodeWithText(context.getString(R.string.nav_ask_notifications)).assertIsDisplayed()

        // Both taps reach the button before the dialog has gone.
        compose.mainClock.autoAdvance = false
        val button = compose.onNodeWithText(context.getString(R.string.nav_continue).lowercase())
        button.performClick()
        button.performClick()
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        assertEquals(1, registry.launches)

        answer(true)

        assertWalking()
    }

    /** A phone's permission dialog: one question at a time, a second one is answered with nothing. */
    private class PhoneRegistry {
        var launches = 0
            private set
        private var open: Int? = null

        private val registry = object : ActivityResultRegistry() {
            override fun <I : Any?, O : Any?> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
                launches++
                if (open != null) {
                    @Suppress("UNCHECKED_CAST")
                    dispatchResult(requestCode, (if (contract is ActivityResultContracts.RequestPermission) false else emptyMap<String, Boolean>()) as O)
                } else {
                    open = requestCode
                }
            }
        }

        val owner = object : ActivityResultRegistryOwner {
            override val activityResultRegistry = registry
        }

        @Suppress("UNCHECKED_CAST")
        fun answer(output: Any) {
            val code = checkNotNull(open) { "no question is open" }
            open = null
            registry.dispatchResult(code, output)
        }
    }
}

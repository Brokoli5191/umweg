package app.brokoli5191.umweg.core.design.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A skeleton waits before it shows, goes with the load, and is read out as one status. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class SkeletonTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun aSkeletonShowsOnlyAfterTheDelayAndGoesWithTheLoad() {
        var loading by mutableStateOf(true)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            UmwegTheme {
                if (rememberSkeletonShown(loading)) SkeletonBlock(Modifier.size(40.dp).testTag("skeleton"))
            }
        }
        compose.mainClock.advanceTimeBy(SKELETON_DELAY_MILLIS - 50)
        compose.onNodeWithTag("skeleton").assertDoesNotExist()
        compose.mainClock.advanceTimeBy(100)
        compose.onNodeWithTag("skeleton").assertExists()
        loading = false
        compose.mainClock.advanceTimeByFrame()
        compose.onNodeWithTag("skeleton").assertDoesNotExist()
    }

    @Test
    fun aFastLoadShowsNoSkeleton() {
        var loading by mutableStateOf(true)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            UmwegTheme {
                if (rememberSkeletonShown(loading)) Box(Modifier.size(40.dp).testTag("skeleton"))
            }
        }
        compose.mainClock.advanceTimeBy(80)
        // Still loading, and nothing drawn for it yet.
        compose.onNodeWithTag("skeleton").assertDoesNotExist()
        loading = false
        compose.mainClock.advanceTimeBy(SKELETON_DELAY_MILLIS * 2)
        compose.onNodeWithTag("skeleton").assertDoesNotExist()
    }

    @Test
    fun aSkeletonThatTakesThePlaceOfAnotherShowsAtOnce() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            UmwegTheme {
                if (rememberSkeletonShown(loading = true, immediate = true)) Box(Modifier.size(40.dp).testTag("skeleton"))
            }
        }
        compose.onNodeWithTag("skeleton").assertExists()
    }

    @Test
    fun theContainerIsTheStatusAndTheShapesAreNoContent() {
        compose.setContent {
            UmwegTheme {
                Column(Modifier.skeletonStatus("Looking...")) {
                    SkeletonLine(MaterialTheme.typography.bodyLarge, 0.6f, Modifier.testTag("line"))
                    SkeletonBlock(Modifier.size(40.dp).testTag("block"))
                }
            }
        }
        val status = compose.onNodeWithContentDescription("Looking...").fetchSemanticsNode()
        assertEquals(LiveRegionMode.Polite, status.config[SemanticsProperties.LiveRegion])
        assertTrue(status.children.isEmpty())
        compose.onNodeWithTag("line").assertDoesNotExist()
        compose.onNodeWithTag("block").assertDoesNotExist()
    }
}

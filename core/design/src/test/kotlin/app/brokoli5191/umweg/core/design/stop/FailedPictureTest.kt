package app.brokoli5191.umweg.core.design.stop

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.test.core.app.ApplicationProvider
import android.content.Context
import app.brokoli5191.umweg.core.design.R
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.poi.Attribution
import app.brokoli5191.umweg.core.wander.poi.Category
import app.brokoli5191.umweg.core.wander.poi.Image
import app.brokoli5191.umweg.core.wander.poi.Poi
import app.brokoli5191.umweg.core.wander.poi.SourceKind
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A picture that fails to load leaves no empty box and no credit: the place looks like one without a picture. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class FailedPictureTest {
    @get:Rule
    val compose = createComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun failing() = Poi(
        "p", Category.Fountain, LatLon(48.0, 16.0), Attribution(SourceKind.OpenStreetMap), name = "Tarnwick",
        image = Image("file:///nonexistent/umweg/picture.jpg", license = "CC BY-SA 4.0", credit = "A. Writer"),
    )

    @Test
    fun theCreditMatcherFindsTheCreditOfAPictureThatHasNotFailed() {
        val stop = failing()
        val credit = context.getString(R.string.stop_picture_by, "A. Writer")
        fun credits() = compose.onAllNodesWithText(credit, substring = true).fetchSemanticsNodes().size

        // Control: in inspection mode no picture is composed, so none can fail, and the credit is
        // there exactly once. It shows that the credit matcher finds what is on screen.
        compose.setContent { UmwegTheme { CompositionLocalProvider(LocalInspectionMode provides true) { StopDetails(stop) } } }
        assertEquals("the credit, while the picture has not failed", 1, credits())
    }

    @Test
    fun aPictureThatFailsToLoadTakesItsBoxAndItsCreditAway() {
        val stop = failing()
        val credit = context.getString(R.string.stop_picture_by, "A. Writer")
        val picture = context.getString(R.string.stop_picture_of, stop.title(context.resources))
        compose.setContent { UmwegTheme { StopDetails(stop) } }
        // Fails with a timeout if the credit stays: the load fails at some point, not at once.
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodesWithText(credit, substring = true).fetchSemanticsNodes().isEmpty() &&
                compose.onAllNodesWithContentDescription(picture).fetchSemanticsNodes().isEmpty()
        }
    }
}

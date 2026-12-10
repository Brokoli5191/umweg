package app.brokoli5191.umweg.core.design.stop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import app.brokoli5191.umweg.core.design.marks
import app.brokoli5191.umweg.core.design.text.PartsText
import app.brokoli5191.umweg.core.design.theme.Palette
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.poi.Attribution
import app.brokoli5191.umweg.core.wander.poi.Category
import app.brokoli5191.umweg.core.wander.poi.Poi
import app.brokoli5191.umweg.core.wander.poi.SourceKind
import app.brokoli5191.umweg.core.wander.poi.Text as PoiText
import java.util.Locale
import kotlin.math.abs
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A place's name and text, and a source line's parts, in a script the hand font lacks are drawn
 * at Material's sizes for their roles, as large as the same words in the system's font at those
 * sizes, read from the pictures drawn. The hand font is set larger than Material's sizes (its letters are small for
 * their size), and the fallback font at the hand font's size came out half as large again as
 * the handwriting around it. So at a larger font scale too, where the system enlarges large
 * sizes by less than small ones. The places are made up.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "en-w411dp-h891dp-xhdpi")
class OtherScriptSizeTest {
    @get:Rule
    val compose = createComposeRule()

    private val density get() = RuntimeEnvironment.getApplication().resources.displayMetrics.density

    /** The sheet for [stop], and under it [words] at Material's sizes for a title and for body text, in the system's font. */
    private fun show(stop: Poi, vararg words: String) {
        val material = Typography()
        compose.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                UmwegTheme(Palette.Light) {
                    Column(Modifier.fillMaxSize().background(UmwegTheme.colors.paper)) {
                        Box(Modifier.testTag("sheet")) { StopDetails(stop) }
                        for ((i, text) in words.withIndex()) {
                            Text(text, Modifier.padding(16.dp).testTag("material-$i"), style = if (i == 0) material.headlineSmall else material.bodyLarge)
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    /** How tall the marks of the node [matcher] finds are, px, from the highest to the lowest. */
    private fun inkHeight(matcher: SemanticsMatcher): Int {
        val node = compose.onNode(matcher, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val lines = compose.marks(Rect(node.left, node.top - 8 * density, node.right, node.bottom + 8 * density)).lines
        return lines.last().last - lines.first().first + 1
    }

    private fun inSheet(text: String) = hasText(text) and hasAnyAncestor(hasTestTag("sheet"))

    private fun assertAsTall(what: String, drawn: Int, material: Int) {
        assertTrue("$what, $drawn px from top to bottom, as tall as at Material's size, $material px", abs(drawn - material) <= 2)
    }

    @Test
    fun aGreekNameAndDescriptionAreDrawnAtMaterialsSizes() = greekNameAndDescription()

    @Test
    @Config(fontScale = 1.3f)
    fun atALargerFontScaleTooTheyAreDrawnAtMaterialsSizes() = greekNameAndDescription()

    @Test
    @Config(fontScale = 2f)
    fun atTheLargestFontScaleTooTheyAreDrawnAtMaterialsSizes() = greekNameAndDescription()

    private fun greekNameAndDescription() {
        // "Stone bridge" and "A bridge of stone."
        val stop = Poi("made-up:1", Category.Historic, LatLon(47.0, 9.0), Attribution(SourceKind.OpenStreetMap), name = "Πέτρινη Γέφυρα", text = PoiText("Γέφυρα από πέτρα."))
        val title = "πέτρινη γέφυρα"
        assertTrue(title == stop.name!!.lowercase(Locale.ENGLISH))
        show(stop, title, "Γέφυρα από πέτρα.")
        val scale = " at font scale ${RuntimeEnvironment.getApplication().resources.configuration.fontScale}"
        assertAsTall("the Greek title's letters$scale", inkHeight(inSheet(title)), inkHeight(hasTestTag("material-0")))
        assertAsTall("the Greek description's letters$scale", inkHeight(inSheet("Γέφυρα από πέτρα.")), inkHeight(hasTestTag("material-1")))
    }

    @Test
    fun aHebrewInscriptionIsDrawnAtMaterialsBodySize() {
        // "An old stone bridge."
        val inscription = "גשר אבן ישן."
        val stop = Poi("made-up:2", Category.Historic, LatLon(47.0, 9.0), Attribution(SourceKind.OpenStreetMap), name = "Kelmarin", text = PoiText(inscription, language = "he", inscription = true))
        show(stop, "kelmarin", inscription)
        assertAsTall("the Hebrew inscription's letters", inkHeight(inSheet(inscription)), inkHeight(hasTestTag("material-1")))
    }

    @Test
    fun aPartInAnotherScriptIsDrawnAtMaterialsSize() {
        // "Trees of Kelmarini", a made-up data set.
        val part = "Δέντρα της Κελμαρίνης"
        compose.setContent {
            UmwegTheme(Palette.Light) {
                Column(Modifier.fillMaxSize().background(UmwegTheme.colors.paper)) {
                    PartsText(listOf(part), MaterialTheme.typography.bodyMedium, UmwegTheme.colors.ink, Modifier.padding(16.dp).testTag("parts"))
                    Text(part, Modifier.padding(16.dp).testTag("material"), style = Typography().bodyMedium)
                }
            }
        }
        compose.waitForIdle()
        assertAsTall("the Greek part's letters", inkHeight(hasTestTag("parts")), inkHeight(hasTestTag("material")))
    }
}

package app.brokoli5191.umweg.core.design.map

import android.content.Context
import androidx.compose.ui.graphics.toArgb
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.umweg.core.design.glyph.Glyph
import app.brokoli5191.umweg.core.design.theme.Palette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The route starts under the start marker: nothing of the map may show inside its ring. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class StartMarkerTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    // Between the ring (inside edge about 4.8 units from the top) and the arrow (top at 8.9), in the 32-unit grid.
    private fun pixelBetweenArrowAndRing(glyph: Glyph, palette: Palette): Int {
        val colors = palette.colors
        val bitmap = OverlayLayers.markerBitmap(context, glyph, colors.pen.toArgb(), colors.paper.toArgb())
        val margin = (bitmap.width - (GlyphMarkerPx(bitmap.width))) / 2
        val unit = (bitmap.width - 2 * margin) / 32f
        return bitmap.getPixel((margin + 16.3f * unit).toInt(), (margin + 7f * unit).toInt())
    }

    @Suppress("FunctionName")
    private fun GlyphMarkerPx(width: Int): Int = width - 2 * kotlin.math.ceil(1.5f * context.resources.displayMetrics.density).toInt()

    @Test
    fun theInsideOfTheStartRingIsOpaquePaperInEveryLook() {
        for (palette in Palette.entries) {
            val paper = palette.colors.paper.toArgb()
            val pixel = pixelBetweenArrowAndRing(Glyph.MarkerStart, palette)
            assertEquals("$palette: opaque", 255, pixel ushr 24)
            // Paper, give or take the pen line's soft edge.
            for (shift in listOf(16, 8, 0)) {
                val d = kotlin.math.abs(((pixel shr shift) and 0xFF) - ((paper shr shift) and 0xFF))
                assertTrue("$palette: pixel ${pixel.toUInt().toString(16)} is not paper ${paper.toUInt().toString(16)}", d <= 8)
            }
        }
    }

    @Test
    fun otherMarkersAreLeftAsTheyAre() {
        // The destination's flag stands on its ring: its pixel here stays transparent or ink, not a fill.
        for (palette in Palette.entries) {
            assertNotEquals("$palette", palette.colors.paper.toArgb(), pixelBetweenArrowAndRing(Glyph.MarkerPosition, palette))
        }
    }
}

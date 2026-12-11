package app.brokoli5191.umweg.core.design.map

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.view.View.MeasureSpec
import android.widget.ImageView
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import org.robolectric.RuntimeEnvironment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The attribution "i" is a 48 dp target around its 21 dp icon. */
@RunWith(RobolectricTestRunner::class)
class AttributionTargetTest {
    private val context = RuntimeEnvironment.getApplication()
    private val density = context.resources.displayMetrics.density
    private fun px(dp: Float) = (dp * density).toInt()

    /** A square of [sizeDp] that fills its bounds, as the info icon does. */
    private inner class Square(sizeDp: Float) : Drawable() {
        private val size = px(sizeDp)
        override fun getIntrinsicWidth() = size
        override fun getIntrinsicHeight() = size
        override fun draw(canvas: Canvas) {
            canvas.drawColor(-0x10000, android.graphics.PorterDuff.Mode.SRC) // clipped to the bounds
        }
        override fun setAlpha(alpha: Int) {}
        override fun setColorFilter(colorFilter: ColorFilter?) {}
        @Deprecated("Deprecated in Java")
        override fun getOpacity() = PixelFormat.TRANSLUCENT
    }

    /** MapLibre's button as it comes: wraps its content, adjusts its bounds to the drawable. */
    private fun button() = ImageView(context).apply {
        adjustViewBounds = true
        setImageDrawable(Square(21f))
    }

    private fun ImageView.layoutWrapped() {
        measure(MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
        layout(0, 0, measuredWidth, measuredHeight)
    }

    @Test
    fun theButtonAsMapLibreMakesItIsTheIconsSize() {
        val view = button().apply { layoutWrapped() }
        assertEquals(px(21f), view.measuredWidth)
        assertEquals(px(21f), view.measuredHeight)
    }

    @Test
    fun theEnlargedButtonMeasuresAtLeast48DpEachWay() {
        val view = button().also { AttributionTarget.enlarge(it) }.apply { layoutWrapped() }
        assertTrue(view.measuredWidth >= px(48f))
        assertTrue(view.measuredHeight >= px(48f))
    }

    @Test
    fun theIconKeepsItsSizeAndSitsInTheMiddle() {
        val view = button().also { AttributionTarget.enlarge(it) }.apply { layoutWrapped() }
        val icon = view.drawable
        // What ImageView does to the canvas before it draws the drawable at its bounds.
        val offsets = mutableListOf<Pair<Float, Float>>()
        val canvas = object : Canvas(Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)) {
            override fun concat(matrix: android.graphics.Matrix?) {
                val v = FloatArray(9).also { matrix!!.getValues(it) }
                offsets += v[android.graphics.Matrix.MTRANS_X] to v[android.graphics.Matrix.MTRANS_Y]
            }
        }
        view.draw(canvas)
        assertEquals(px(21f), icon.bounds.width())
        assertEquals(px(21f), icon.bounds.height())
        val middle = (view.width - px(21f)) / 2f
        // ImageView rounds the offset to whole pixels.
        assertEquals(1, offsets.size)
        assertEquals(middle, offsets[0].first, 0.5f)
        assertEquals(middle, offsets[0].second, 0.5f)
    }

    @Test
    fun theMarginsAreSmallerByTheTargetsPaddingButNeverBelowZero() {
        assertEquals(13.5.dp, AttributionTarget.Padding)
        assertEquals(10.5.dp, AttributionTarget.margin(24.dp))
        assertEquals(0.dp, AttributionTarget.margin(8.dp))
        assertEquals(0.dp, AttributionTarget.margin(0.dp))
    }

    @Test
    fun aTargetPlacedByTheScreenKeepsItsPlaceInEitherDirection() {
        val place = PaddingValues(start = 99.dp, top = 99.dp, end = 72.dp, bottom = 130.dp)
        for (direction in LayoutDirection.entries) {
            assertEquals(direction.name, 72.dp to 130.dp, AttributionTarget.margins(place, direction, endMargin = 8.dp, bottomMargin = 24.dp))
        }
        // Placed by the map: the bare icon's margins, smaller by the target's padding.
        assertEquals(0.dp to 10.5.dp, AttributionTarget.margins(null, LayoutDirection.Ltr, endMargin = 8.dp, bottomMargin = 24.dp))
        // The text keeps clear of the icon in the target's middle, which ends this far up.
        assertEquals(72.dp + 13.5.dp + 21.dp, AttributionTarget.iconInnerEdgeOfTarget(72.dp))
        assertEquals(130.dp + 13.5.dp + 21.dp, AttributionTarget.iconTopOfTarget(130.dp))
    }

    @Test
    fun theTextKeepsClearOfTheIconNotOfTheTarget() {
        // Room for the margin: the icon's inner edge is where the bare icon's was.
        assertEquals(24.dp + 21.dp, AttributionTarget.iconInnerEdge(24.dp))
        // Margin too small: the target sits at the edge and the icon is that much further in.
        assertEquals(13.5.dp + 21.dp, AttributionTarget.iconInnerEdge(8.dp))
    }
}

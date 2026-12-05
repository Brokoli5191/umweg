package app.brokoli5191.umweg.core.design.map

import android.content.Context
import android.widget.ImageView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView

/** The map with an attribution "i" that is a 48 dp touch target (MapLibre's own is 21 dp). */
internal class UmwegMapView(context: Context, options: MapLibreMapOptions) : MapView(context, options) {
    override fun initialiseAttributionView(): ImageView =
        super.initialiseAttributionView().also { AttributionTarget.enlarge(it) }
}

/** Sizes and places the attribution button; see [UmwegMapView]. */
internal object AttributionTarget {
    /** The smallest touch target (Material and the Android accessibility guidance). */
    val Size: Dp = 48.dp

    /** The icon of `maplibre_info_bg_selector` (MapLibre 13.8.0): a 21 dp vector, drawn at its own size. */
    val IconSize: Dp = 21.dp

    /** The empty margin around the icon inside the target, per side. */
    val Padding: Dp = (Size - IconSize) / 2

    /**
     * Makes [view] at least [Size] each way with its drawable at its own size in the middle.
     * MapLibre makes it wrap its content with `adjustViewBounds`, which gives the icon's 21 dp.
     */
    fun enlarge(view: ImageView) {
        val density = view.resources.displayMetrics.density
        view.adjustViewBounds = false
        view.scaleType = ImageView.ScaleType.CENTER
        view.minimumWidth = (Size.value * density).toInt()
        view.minimumHeight = (Size.value * density).toInt()
    }

    /**
     * The margin to give MapLibre for the target, so the icon stays where a [margin] around the
     * bare icon would put it: the target is [Padding] larger on every side. Where [margin] is
     * smaller than that, the target sits at the edge (a margin is never below 0) and the icon
     * ends up [Padding] minus [margin] further in.
     */
    fun margin(margin: Dp): Dp = max(0.dp, margin - Padding)

    /**
     * How far from the end edge the icon's inner edge is for a bare-icon [margin], with the
     * enlarged target: what the attribution text has to keep clear of.
     */
    fun iconInnerEdge(margin: Dp): Dp = margin(margin) + Padding + IconSize
}

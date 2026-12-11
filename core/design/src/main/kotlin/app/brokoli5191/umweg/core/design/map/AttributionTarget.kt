package app.brokoli5191.umweg.core.design.map

import android.content.Context
import android.widget.ImageView
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView

/** The map with an attribution "i" that is a 48 dp touch target (MapLibre's own is 21 dp). */
internal class UmwegMapView(context: Context, options: MapLibreMapOptions) : MapView(context, options) {
    override fun initialiseAttributionView(): ImageView =
        super.initialiseAttributionView().also { AttributionTarget.enlarge(it) }
}

/** The attribution "i" button's touch target, a square this wide, for a screen that places it itself ([UmwegMap]). */
val AttributionTargetSize: Dp get() = AttributionTarget.Size

/**
 * How far inside its target ([AttributionTargetSize]) the attribution "i" icon is, on every side:
 * how far a screen that places the target itself may let it reach over what the icon must not
 * cover.
 */
val AttributionIconInset: Dp get() = AttributionTarget.Padding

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
    fun iconInnerEdge(margin: Dp): Dp = iconInnerEdgeOfTarget(margin(margin))

    /** How far from the end edge the icon's inner edge is with the target's end [targetEnd] from it. */
    fun iconInnerEdgeOfTarget(targetEnd: Dp): Dp = targetEnd + Padding + IconSize

    /** How far above the bottom edge the icon's top is with the target's bottom [targetBottom] above it. */
    fun iconTopOfTarget(targetBottom: Dp): Dp = targetBottom + Padding + IconSize

    /**
     * The target's margins from the map's end and bottom edges, in that order: the end and the
     * bottom of [place] where a screen places the button itself, else those that keep the bare icon
     * [endMargin] from the end and [bottomMargin] from the bottom ([margin]).
     */
    fun margins(place: PaddingValues?, layoutDirection: LayoutDirection, endMargin: Dp, bottomMargin: Dp): Pair<Dp, Dp> =
        if (place == null) margin(endMargin) to margin(bottomMargin) else place.calculateEndPadding(layoutDirection) to place.calculateBottomPadding()
}

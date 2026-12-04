package app.brokoli5191.umweg.core.design.map

import android.animation.ValueAnimator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.view.doOnLayout
import app.brokoli5191.umweg.core.wander.geo.BoundingBox
import app.brokoli5191.umweg.core.wander.geo.LatLon
import kotlin.math.roundToInt
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdate
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView

/**
 * The camera of an [UmwegMap]: moves it and reports where it rests. A move asked for before the
 * map is ready runs once it is; only the last one counts. Survives configuration changes.
 */
@Stable
class UmwegMapState internal constructor(restored: MapCamera?) {
    /** Where the camera came to rest last; null until the map has moved at all. */
    var camera: MapCamera? by mutableStateOf(restored)
        private set

    /** Counts the camera moves started by hand (a pan, a pinch); a map that follows the walker stops on one. */
    var gestureMoves: Int by mutableIntStateOf(0)
        private set

    private var map: MapLibreMap? = null
    private var view: MapView? = null
    private var pending: Move? = restored?.let { Move.Center(it.center, it.zoom, animate = false) }

    /** Content padding in px (left, top, right, bottom), kept up to date by [UmwegMap]. */
    private var padding = IntArray(4)
    private var marginPx = 0

    /** Shows all of [points], inside the content padding. */
    fun showAll(points: List<LatLon>) = request(Move.Fit(points))

    /** Centers the camera on [point] (inside the content padding) at [zoom]. */
    fun center(point: LatLon, zoom: Double = STREET_ZOOM) = request(Move.Center(point, zoom, animate = true))

    private fun request(move: Move) {
        val map = map
        val view = view
        if (map == null || view == null) {
            pending = move
            return
        }
        view.doOnLayout { run(map, it.width, it.height, move) }
    }

    internal fun attach(map: MapLibreMap, view: MapView, marginPx: Int) {
        this.map = map
        this.view = view
        this.marginPx = marginPx
        map.addOnCameraMoveStartedListener { reason ->
            if (reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) gestureMoves++
        }
        map.addOnCameraIdleListener {
            val position = map.cameraPosition
            position.target?.let { camera = MapCamera(LatLon(it.latitude, it.longitude.wrapLongitude()), position.zoom) }
        }
        pending?.let {
            pending = null
            request(it)
        }
    }

    internal fun detach() {
        map = null
        view = null
    }

    internal fun setPadding(left: Int, top: Int, right: Int, bottom: Int) {
        padding = intArrayOf(left, top, right, bottom)
    }

    private fun run(map: MapLibreMap, width: Int, height: Int, move: Move) {
        val insets = insets(width, height)
        val update: CameraUpdate = when (move) {
            is Move.Center -> centerUpdate(move.point, move.zoom, insets)
            is Move.Fit -> {
                val box = BoundingBox.around(move.points) ?: return
                if (box.north - box.south < MIN_SPAN_DEGREES && box.east - box.west < MIN_SPAN_DEGREES) {
                    centerUpdate(LatLon((box.north + box.south) / 2, (box.east + box.west) / 2), STREET_ZOOM, insets)
                } else {
                    val bounds = LatLngBounds.from(box.north, box.east, box.south, box.west)
                    CameraUpdateFactory.newLatLngBounds(bounds, insets[0] + marginPx, insets[1] + marginPx, insets[2] + marginPx, insets[3] + marginPx)
                }
            }
        }
        // No camera flight when the system turns animations off.
        if (move.animate && ValueAnimator.areAnimatorsEnabled()) map.animateCamera(update, CAMERA_MOVE_MS) else map.moveCamera(update)
    }

    private fun centerUpdate(point: LatLon, zoom: Double, insets: IntArray): CameraUpdate =
        CameraUpdateFactory.newCameraPosition(
            CameraPosition.Builder()
                .target(LatLng(point.lat, point.lon))
                .zoom(zoom)
                .padding(insets[0].toDouble(), insets[1].toDouble(), insets[2].toDouble(), insets[3].toDouble())
                .build(),
        )

    /**
     * The content padding, scaled down if it would leave less than a quarter of the view for
     * the map itself (a tall panel on a small or landscape screen).
     */
    private fun insets(width: Int, height: Int): IntArray {
        val horizontal = scale(padding[0] + padding[2] + 2 * marginPx, width)
        val vertical = scale(padding[1] + padding[3] + 2 * marginPx, height)
        return intArrayOf(
            (padding[0] * horizontal).roundToInt(),
            (padding[1] * vertical).roundToInt(),
            (padding[2] * horizontal).roundToInt(),
            (padding[3] * vertical).roundToInt(),
        )
    }

    private fun scale(used: Int, size: Int): Float {
        val allowed = size * (1f - MIN_VISIBLE_FRACTION)
        return if (used <= allowed || used == 0) 1f else (allowed / used).coerceAtLeast(0f)
    }

    private sealed interface Move {
        val animate: Boolean

        data class Center(val point: LatLon, val zoom: Double, override val animate: Boolean) : Move

        data class Fit(val points: List<LatLon>) : Move {
            override val animate: Boolean get() = true
        }
    }

    companion object {
        /** About a dozen blocks across: the scale for one place or the current position. */
        const val STREET_ZOOM = 15.0

        private const val CAMERA_MOVE_MS = 700
        private const val MIN_SPAN_DEGREES = 1e-5
        private const val MIN_VISIBLE_FRACTION = 0.25f

        internal val Saver: Saver<UmwegMapState, DoubleArray> = Saver(
            save = { state -> state.camera?.let { doubleArrayOf(it.center.lat, it.center.lon, it.zoom) } },
            restore = { UmwegMapState(MapCamera(LatLon(it[0], it[1]), it[2])) },
        )
    }
}

/** An [UmwegMapState] that keeps the camera across configuration changes. */
@Composable
fun rememberUmwegMapState(): UmwegMapState = rememberSaveable(saver = UmwegMapState.Saver) { UmwegMapState(restored = null) }

/** MapLibre reports longitudes past ±180 after panning across the antimeridian. */
private fun Double.wrapLongitude(): Double = ((this + 180.0) % 360.0 + 360.0) % 360.0 - 180.0

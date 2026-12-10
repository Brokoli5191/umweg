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
import kotlin.math.hypot
import kotlin.math.pow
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
 * map is ready runs once it is; only the last one counts. Survives configuration changes, and
 * a screen that is left and comes back, if its saved state is kept (rememberSaveable).
 *
 * A restored map keeps its camera: the one move that repeats the last one made before (the
 * screen asks again for what it showed) is dropped; a different one runs, from the restored
 * camera. It also remembers which route and stops it has already drawn in, so they are not
 * drawn in again, and says while a camera flight it was asked for is still under way, so that
 * the plan's pen waits for it ([cameraBusy]). A fit the camera all but shows already, while it
 * is at rest, is not flown: the pen does not wait for a flight hardly seen ([keepsCamera]).
 */
@Stable
class UmwegMapState internal constructor(
    restoredCamera: MapCamera? = null,
    restoredLastMove: Int? = null,
    restoredRevealedRoute: Int? = null,
    restoredShownStops: Set<String> = emptySet(),
    restoredRevealedRevision: Int? = null,
    restoredRevealedToken: Long? = null,
) {
    /** Where the camera came to rest last; null until the map has moved at all. */
    var camera: MapCamera? by mutableStateOf(restoredCamera)
        private set

    /** Counts the camera moves started by hand (a pan, a pinch); a map that follows the walker stops on one. */
    var gestureMoves: Int by mutableIntStateOf(0)
        private set

    private var map: MapLibreMap? = null
    private var view: MapView? = null

    /** The camera to go back to once the map is ready, before any move asked for. */
    private var cameraToRestore: MapCamera? = restoredCamera

    /** A move asked for before the map was ready. */
    internal var pending: Move? = null
        private set

    /** The last move asked for, as [Move.hashCode]; saved. */
    private var lastMove: Int? = restoredLastMove

    /** What a move asked for right after a restore must differ from to run: see [accept]. */
    private var repeatOfLastMove: Int? = restoredLastMove

    /** The route drawn in already, as its hashCode; the map's own, kept here to be saved. */
    internal var revealedRoute: Int? = restoredRevealedRoute

    /**
     * The revision of the plan's route drawn in already (see [MapOverlay.routeRevision]), with
     * [revealedRoute] and the token of the view model that counted it ([revealedToken]). Saved: a
     * view model made again counts from the start under another token, and its routes are drawn in.
     */
    internal var revealedRevision: Int? = restoredRevealedRevision
        private set

    /** The [MapOverlay.routeToken] of [revealedRevision]. */
    internal var revealedToken: Long? = restoredRevealedToken
        private set

    /**
     * True from an animated move asked for until the camera has come to rest there, or the flight
     * was cut short (by a hand on the map, or by the next move). An instant move, with the
     * system's animations off, holds nothing up.
     */
    internal var cameraBusy: Boolean by mutableStateOf(false)
        private set

    /** Counts the moves; only the end of the latest one frees [cameraBusy]. */
    private var flight = 0

    /**
     * True while MapLibre moves the camera, by a hand, a fling or a flight: from the start of a
     * move until the camera is idle again. MapLibre reports both a moment after they happen (on
     * the main thread, in order), and its camera position is up to date again when it reports
     * the camera idle; during a fling or the glide after a pinch it is not.
     */
    internal var cameraMoving = false
        private set

    /** The stops that popped in already. */
    internal var shownStops: Set<String> = restoredShownStops

    /**
     * Whether the plan's [route] of [revision], counted under [token], is to be drawn in: one with
     * a line that this map, or the one it was made again from, has not drawn in. Counted as drawn
     * in from now on, so a draw-in cut short (the theme changed, the map was made again) is not
     * started again.
     */
    internal fun drawIn(token: Long, revision: Int, route: List<LatLon>): Boolean {
        val key = route.hashCode()
        if (route.size < 2 || (token == revealedToken && revision == revealedRevision && key == revealedRoute)) return false
        revealedToken = token
        revealedRevision = revision
        revealedRoute = key
        return true
    }

    /** Content padding in px (left, top, right, bottom), kept up to date by [UmwegMap]. */
    private var padding = IntArray(4)
    private var marginPx = 0

    /** How far, in px, a fit may leave the route from where it would put it, and not be flown. */
    private var stillPx = 0f

    /** Shows all of [points], inside the content padding. */
    fun showAll(points: List<LatLon>) = request(Move.Fit(points))

    /** Centers the camera on [point] (inside the content padding) at [zoom]. */
    fun center(point: LatLon, zoom: Double = STREET_ZOOM) = request(Move.Center(point, zoom, animate = true))

    /** False for the first move after a restore that repeats the last one made before it. */
    private fun accept(move: Move): Boolean {
        val repeated = move.hashCode() == repeatOfLastMove
        repeatOfLastMove = null
        if (!repeated) lastMove = move.hashCode()
        return !repeated
    }

    private fun request(move: Move) {
        if (!accept(move)) return
        // Until it has run, a flight to come holds things up as one under way does.
        flight++
        cameraBusy = move.animate && ValueAnimator.areAnimatorsEnabled()
        val map = map
        val view = view
        if (map == null || view == null) {
            pending = move
            return
        }
        view.doOnLayout { run(map, it.width, it.height, move) }
    }

    internal fun attach(map: MapLibreMap, view: MapView, marginPx: Int, stillPx: Float = 0f) {
        this.map = map
        this.view = view
        this.marginPx = marginPx
        this.stillPx = stillPx
        map.addOnCameraMoveStartedListener(::cameraMoveStarted)
        map.addOnCameraIdleListener { cameraIdle(map.cameraPosition) }
        cameraToRestore?.let {
            cameraToRestore = null
            val move = Move.Center(it.center, it.zoom, animate = false)
            view.doOnLayout { v -> run(map, v.width, v.height, move) }
        }
        pending?.let {
            pending = null
            view.doOnLayout { v -> run(map, v.width, v.height, it) }
        }
    }

    internal fun detach() {
        map = null
        view = null
        flight++
        cameraBusy = false
        cameraMoving = false
    }

    /** MapLibre's camera has started to move, for [reason]: a hand on the map is a move by a gesture. */
    internal fun cameraMoveStarted(reason: Int) {
        cameraMoving = true
        if (reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) gestureMoves++
    }

    /** MapLibre's camera has come to rest, at [position]. */
    internal fun cameraIdle(position: CameraPosition) {
        cameraMoving = false
        position.target?.let { camera = MapCamera(LatLon(it.latitude, it.longitude.wrapLongitude()), position.zoom) }
    }

    /**
     * Whether a fit is not flown, and the camera stays as it is: only while the camera is at rest,
     * and if [almostThere] says it all but shows the fit already. A move under way (a fling, a
     * flight to a place just picked) would go on, and end somewhere else; a flight stops it.
     */
    internal fun keepsCamera(almostThere: () -> Boolean): Boolean = !cameraMoving && almostThere()

    internal fun setPadding(left: Int, top: Int, right: Int, bottom: Int) {
        padding = intArrayOf(left, top, right, bottom)
    }

    private fun run(map: MapLibreMap, width: Int, height: Int, move: Move) {
        // Until it has run, the move holds the pen; a flight, until MapLibre calls back (on the
        // main thread: at the end, when cut short, or at once for a move to where the camera is).
        val id = startFlight()
        val insets = insets(width, height)
        val update: CameraUpdate = when (move) {
            is Move.Center -> centerUpdate(move.point, move.zoom, insets)
            is Move.Fit -> {
                val box = BoundingBox.around(move.points) ?: return landed(id)
                if (box.north - box.south < MIN_SPAN_DEGREES && box.east - box.west < MIN_SPAN_DEGREES) {
                    centerUpdate(LatLon((box.north + box.south) / 2, (box.east + box.west) / 2), STREET_ZOOM, insets)
                } else {
                    val bounds = LatLngBounds.from(box.north, box.east, box.south, box.west)
                    val fit = IntArray(4) { side -> insets[side] + marginPx }
                    // The camera rests all but there: it stays, and the pen sets off at once.
                    if (keepsCamera { showsAlmost(map, bounds, fit, width, height) }) return landed(id)
                    CameraUpdateFactory.newLatLngBounds(bounds, fit[0], fit[1], fit[2], fit[3])
                }
            }
        }
        // No camera flight when the system turns animations off.
        if (move.animate && ValueAnimator.areAnimatorsEnabled()) map.animateCamera(update, CAMERA_MOVE_MS, landing(id)) else moveNow(map, update, id)
    }

    /** A move without a flight: the camera is there, nothing waits for it. */
    private fun moveNow(map: MapLibreMap, update: CameraUpdate, id: Int) {
        map.moveCamera(update)
        landed(id)
    }

    /**
     * A camera move starts: it holds the pen until it has [landed]. Returns its id, which tells it
     * from the moves after it. Tests start flights with it, and end them through [landing].
     */
    internal fun startFlight(): Int {
        cameraBusy = true
        return ++flight
    }

    /** What MapLibre calls when the flight [id] has ended, or was cut short (by a hand, by the next move). */
    internal fun landing(id: Int) = object : MapLibreMap.CancelableCallback {
        override fun onCancel() = landed(id)

        override fun onFinish() = landed(id)
    }

    /** The move [id] has ended: unless a later one is on its way, nothing waits for the camera. */
    private fun landed(id: Int) {
        if (id == flight) cameraBusy = false
    }

    /**
     * Whether the camera shows [bounds] nearly as their fit inside [padding] would: no point of the
     * [width] × [height] view would move by more than [stillPx] to get there. The fit keeps the
     * camera's bearing and tilt (MapLibre's getCameraForLatLngBounds takes the current ones).
     */
    private fun showsAlmost(map: MapLibreMap, bounds: LatLngBounds, padding: IntArray, width: Int, height: Int): Boolean {
        val now = map.cameraPosition
        val fit = map.getCameraForLatLngBounds(bounds, padding) ?: return false
        val center = fit.target ?: return false
        // The fit's center: where it is on the screen now, and where the fit puts it, in the middle
        // of its padding. MapLibre (13.8.0) always gives the padding back with the fit, in px; it
        // is null only by its type.
        val from = map.projection.toScreenLocation(center)
        val inset = fit.padding ?: return false
        val toX = inset[0] + (width - inset[0] - inset[2]) / 2
        val toY = inset[1] + (height - inset[1] - inset[3]) / 2
        return movesHardly(width.toFloat(), height.toFloat(), from.x, from.y, toX.toFloat(), toY.toFloat(), fit.zoom - now.zoom, stillPx)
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

    internal sealed interface Move {
        val animate: Boolean

        data class Center(val point: LatLon, val zoom: Double, override val animate: Boolean) : Move

        data class Fit(val points: List<LatLon>) : Move {
            override val animate: Boolean get() = true
        }
    }

    companion object {
        /** About a dozen blocks across: the scale for one place or the current position. */
        const val STREET_ZOOM = 15.0

        /** How long an animated camera move takes. */
        internal const val CAMERA_MOVE_MS = 700
        private const val MIN_SPAN_DEGREES = 1e-5
        private const val MIN_VISIBLE_FRACTION = 0.25f

        /**
         * Saved as a list of plain values: the camera (lat, lon, zoom or nulls), the rest (the
         * last two added in 1.2.0: the revision drawn in, and its view model's token).
         */
        internal val Saver: Saver<UmwegMapState, ArrayList<Any?>> = Saver(
            save = { state ->
                val camera = state.camera
                arrayListOf(
                    camera?.center?.lat,
                    camera?.center?.lon,
                    camera?.zoom,
                    state.lastMove,
                    state.revealedRoute,
                    ArrayList(state.shownStops),
                    state.revealedRevision,
                    state.revealedToken,
                )
            },
            restore = { saved ->
                val lat = saved[0] as Double?
                val lon = saved[1] as Double?
                val zoom = saved[2] as Double?
                @Suppress("UNCHECKED_CAST")
                UmwegMapState(
                    restoredCamera = if (lat != null && lon != null && zoom != null) MapCamera(LatLon(lat, lon), zoom) else null,
                    restoredLastMove = saved[3] as Int?,
                    restoredRevealedRoute = saved[4] as Int?,
                    restoredShownStops = (saved[5] as List<String>).toSet(),
                    restoredRevealedRevision = saved.getOrNull(6) as Int?,
                    restoredRevealedToken = saved.getOrNull(7) as Long?,
                )
            },
        )
    }
}

/** An [UmwegMapState] that keeps the camera across configuration changes. */
@Composable
fun rememberUmwegMapState(): UmwegMapState = rememberSaveable(saver = UmwegMapState.Saver) { UmwegMapState() }

/**
 * Whether a camera move is hardly one: no point of a [width] × [height] view moves by more than
 * [stillPx]. The move takes what is at ([fromX], [fromY]) to ([toX], [toY]) and zooms by
 * [zoomChange] around it, turning and tilting nothing, as a fit does.
 */
internal fun movesHardly(width: Float, height: Float, fromX: Float, fromY: Float, toX: Float, toY: Float, zoomChange: Double, stillPx: Float): Boolean {
    val grow = (2.0.pow(zoomChange) - 1).toFloat()
    // The same shift and scale everywhere: the point that moves farthest is a corner of the view.
    return listOf(0f to 0f, width to 0f, 0f to height, width to height).all { (x, y) ->
        hypot(toX - fromX + (x - fromX) * grow, toY - fromY + (y - fromY) * grow) <= stillPx
    }
}

/** MapLibre reports longitudes past ±180 after panning across the antimeridian. */
private fun Double.wrapLongitude(): Double = ((this + 180.0) % 360.0 + 360.0) % 360.0 - 180.0

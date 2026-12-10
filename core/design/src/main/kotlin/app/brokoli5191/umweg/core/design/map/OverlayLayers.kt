package app.brokoli5191.umweg.core.design.map

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.ContextCompat
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withTranslation
import app.brokoli5191.umweg.core.design.glyph.Glyph
import app.brokoli5191.umweg.core.design.glyph.GlyphDefaults
import app.brokoli5191.umweg.core.design.glyph.GlyphGroup
import app.brokoli5191.umweg.core.design.theme.UmwegColors
import app.brokoli5191.umweg.core.wander.geo.LatLon
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonOptions
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point

/** What the plan's route effect sends to the map: [OverlayLayers], or a recording of it in tests. */
internal interface RouteLayers {
    fun setRoute(path: List<LatLon>)

    fun setBaseline(path: List<LatLon>)

    /** Shows the route line up to [fraction] of its length, as if a pen were drawing it. */
    fun setReveal(fraction: Float)

    /**
     * Draws [stops]; [progress] is how far each one has popped in (missing: fully). A stop
     * overshoots its size and wobbles a little on the way in.
     */
    fun setStops(stops: List<MapStop>, progress: (String) -> Float = { 1f })
}

/**
 * The [MapOverlay] as MapLibre sources and layers in one loaded [Style]. A new style (the
 * theme changed) needs a new instance; calls on a style that is no longer loaded do nothing.
 */
internal class OverlayLayers private constructor(private val style: Style, private val pen: Int) : RouteLayers {

    override fun setRoute(path: List<LatLon>) = setLine(ROUTE, path)

    override fun setBaseline(path: List<LatLon>) = setLine(BASELINE, path)

    private fun setLine(id: String, path: List<LatLon>) {
        val source = source(id) ?: return
        if (path.size < 2) {
            source.setGeoJson(FeatureCollection.fromFeatures(emptyList()))
        } else {
            source.setGeoJson(LineString.fromLngLats(path.map { Point.fromLngLat(it.lon, it.lat) }))
        }
    }

    override fun setReveal(fraction: Float) {
        if (!style.isFullyLoaded) return
        style.getLayer(ROUTE)?.setProperties(PropertyFactory.lineGradient(revealGradient(fraction, pen)))
    }

    fun setMarkers(overlay: MapOverlay) {
        setPoint(START, overlay.start, bearing = null)
        setPoint(DESTINATION, overlay.destination, bearing = null)
        setPoint(POSITION, overlay.position?.point, overlay.position?.bearing)
    }

    override fun setStops(stops: List<MapStop>, progress: (String) -> Float) {
        val source = source(STOPS) ?: return
        source.setGeoJson(
            FeatureCollection.fromFeatures(
                stops.map { stop ->
                    val p = progress(stop.id).coerceIn(0f, 1f)
                    Feature.fromGeometry(Point.fromLngLat(stop.position.lon, stop.position.lat)).apply {
                        addStringProperty(ID, stop.id)
                        addStringProperty(GLYPH, stop.glyph.name)
                        addNumberProperty(SCALE, popScale(p))
                        addNumberProperty(ROTATE, popWobble(p))
                    }
                },
            ),
        )
    }

    private fun setPoint(id: String, point: LatLon?, bearing: Float?) {
        val source = source(id) ?: return
        if (point == null) {
            source.setGeoJson(FeatureCollection.fromFeatures(emptyList()))
            return
        }
        val feature = Feature.fromGeometry(Point.fromLngLat(point.lon, point.lat))
        feature.addNumberProperty(BEARING, bearing ?: 0f)
        source.setGeoJson(feature)
    }

    private fun source(id: String): GeoJsonSource? = if (style.isFullyLoaded) style.getSourceAs(id) else null

    companion object {
        // Layer and source ids are the same; they only need to differ from the basemap's.
        private const val ROUTE = "umweg-route"
        private const val BASELINE = "umweg-baseline"
        private const val START = "umweg-start"
        private const val DESTINATION = "umweg-destination"
        private const val POSITION = "umweg-position"
        private const val BEARING = "bearing"

        /** The layer of the stops, for hit tests on taps. */
        const val STOPS = "umweg-stops"

        /** Feature properties of a stop. */
        const val ID = "id"
        private const val GLYPH = "glyph"
        private const val SCALE = "scale"
        private const val ROTATE = "rotate"

        /** dp; "a thick pen-blue line" (docs/SPEC.md, flow A). */
        private const val ROUTE_WIDTH = 6f

        /** dp; "the direct route as a thin dashed grey line". */
        private const val BASELINE_WIDTH = 2f

        /** Dash and gap, in line widths. */
        private val BaselineDashes = arrayOf(3f, 2.5f)

        /** dp; a paper rim that keeps a marker legible on a busy map. */
        private const val MARKER_RIM = 1.5f

        /**
         * The flag stands on the ring at the foot of its pole, at (11, 26.8) in the 32-unit
         * grid of design/glyphs/marker_destination.svg; the offset moves that point onto the
         * destination. A redrawn flag needs a new anchor here.
         */
        private val DestinationFoot = floatArrayOf(11f, 26.8f)

        fun install(context: Context, style: Style, colors: UmwegColors): OverlayLayers {
            val pen = colors.pen.toArgb()
            val penDim = colors.penDim.toArgb()
            val rim = colors.paper.toArgb()
            val glyphs = listOf(Glyph.MarkerStart, Glyph.MarkerDestination, Glyph.MarkerPosition) +
                Glyph.entries.filter { it.group == GlyphGroup.Category }
            for (glyph in glyphs) style.addImage(glyph.name, markerBitmap(context, glyph, pen, rim))
            style.addSource(GeoJsonSource(ROUTE, GeoJsonOptions().withLineMetrics(true)))
            for (id in listOf(BASELINE, STOPS, START, DESTINATION, POSITION)) style.addSource(GeoJsonSource(id))

            val baseline = LineLayer(BASELINE, BASELINE).withProperties(
                PropertyFactory.lineCap(Property.LINE_CAP_BUTT),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
                PropertyFactory.lineWidth(BASELINE_WIDTH),
                PropertyFactory.lineColor(penDim),
                PropertyFactory.lineDasharray(BaselineDashes),
            )

            val route = LineLayer(ROUTE, ROUTE).withProperties(
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
                PropertyFactory.lineWidth(ROUTE_WIDTH),
                PropertyFactory.lineGradient(revealGradient(0f, pen)),
            )
            // Under the basemap's labels, so street names stay readable on the route; the
            // direct walk under the route, where they share streets.
            val firstLabels = style.layers.firstOrNull { it is SymbolLayer }?.id
            for (layer in listOf(baseline, route)) {
                if (firstLabels != null) style.addLayerBelow(layer, firstLabels) else style.addLayer(layer)
            }

            // Above the route, under the start, destination and position markers.
            style.addLayer(
                SymbolLayer(STOPS, STOPS).withProperties(
                    PropertyFactory.iconImage(Expression.get(GLYPH)),
                    PropertyFactory.iconSize(Expression.get(SCALE)),
                    PropertyFactory.iconRotate(Expression.get(ROTATE)),
                    PropertyFactory.iconAllowOverlap(true),
                    PropertyFactory.iconIgnorePlacement(true),
                ),
            )
            val scale = GlyphDefaults.MapMarkerSize.value / Glyph.MarkerDestination.size.value
            val half = Glyph.MarkerDestination.size.value / 2
            style.addLayer(marker(START, Glyph.MarkerStart))
            style.addLayer(
                marker(DESTINATION, Glyph.MarkerDestination).withProperties(
                    PropertyFactory.iconOffset(arrayOf((half - DestinationFoot[0]) * scale, (half - DestinationFoot[1]) * scale)),
                ),
            )
            style.addLayer(
                marker(POSITION, Glyph.MarkerPosition).withProperties(
                    PropertyFactory.iconRotate(Expression.get(BEARING)),
                    PropertyFactory.iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_MAP),
                    PropertyFactory.iconPitchAlignment(Property.ICON_PITCH_ALIGNMENT_MAP),
                ),
            )
            return OverlayLayers(style, pen)
        }

        private fun marker(id: String, glyph: Glyph): SymbolLayer = SymbolLayer(id, id).withProperties(
            PropertyFactory.iconImage(glyph.name),
            PropertyFactory.iconAllowOverlap(true),
            PropertyFactory.iconIgnorePlacement(true),
        )

        /**
         * The start marker's ring in the 32-unit grid of design/glyphs/marker_start.svg: its centre
         * and a radius inside the ring's outer edge (13.3), so that the paper filling it reaches
         * under the pen line. A redrawn ring needs new numbers here.
         */
        private val StartRingCentre = floatArrayOf(16.3f, 15.9f)
        private const val START_RING_FILL_RADIUS = 12.5f
        private const val GLYPH_GRID = 32f

        /**
         * The glyph at map-marker size in [color] over a thin rim of [rim], at the display's
         * density so MapLibre lays it out in dp. The start marker is a ring with an arrow inside:
         * its inside is filled with [rim], the paper, so that the route line, which starts under
         * it, does not show between the arrow and the ring (it read as an "i").
         */
        internal fun markerBitmap(context: Context, glyph: Glyph, color: Int, rim: Int): Bitmap {
            val metrics = context.resources.displayMetrics
            val size = (GlyphDefaults.MapMarkerSize.value * metrics.density).roundToInt()
            val rimPx = MARKER_RIM * metrics.density
            val margin = ceil(rimPx).toInt()
            val bitmap = createBitmap(size + 2 * margin, size + 2 * margin)
            bitmap.density = metrics.densityDpi
            val drawable = checkNotNull(ContextCompat.getDrawable(context, glyph.drawable)).mutate()
            drawable.setBounds(margin, margin, margin + size, margin + size)
            val canvas = Canvas(bitmap)
            if (glyph == Glyph.MarkerStart) {
                val unit = size / GLYPH_GRID
                val paper = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = rim }
                canvas.drawCircle(margin + StartRingCentre[0] * unit, margin + StartRingCentre[1] * unit, START_RING_FILL_RADIUS * unit, paper)
            }
            drawable.setTint(rim)
            for (i in 0 until 8) {
                val angle = i * PI / 4
                canvas.withTranslation((rimPx * cos(angle)).toFloat(), (rimPx * sin(angle)).toFloat()) { drawable.draw(this) }
            }
            drawable.setTint(color)
            drawable.draw(canvas)
            return bitmap
        }
    }
}

/** Size of a popping stop at [progress] (0 to 1): grows past full size, then settles. */
internal fun popScale(progress: Float): Float {
    if (progress >= 1f) return 1f
    // Ease-out with a slight overshoot ("back" easing).
    val t = progress - 1f
    return 1f + (POP_OVERSHOOT + 1f) * t * t * t + POP_OVERSHOOT * t * t
}

/** Rotation in degrees of a popping stop: a small swing that dies out. */
internal fun popWobble(progress: Float): Float {
    if (progress >= 1f || progress <= 0f) return 0f
    return (POP_WOBBLE_DEGREES * sin(progress * 3 * PI) * (1 - progress)).toFloat()
}

private const val POP_OVERSHOOT = 1.70158f
private const val POP_WOBBLE_DEGREES = 12.0

/**
 * Pen color along the line up to [fraction], transparent after it. A hard step, like the wet
 * end of an ink line; past 1 the whole line shows.
 */
internal fun revealGradient(fraction: Float, color: Int): Expression = Expression.step(
    Expression.lineProgress(),
    Expression.color(color),
    Expression.stop(revealStop(fraction), Expression.color(Color.TRANSPARENT)),
)

/** Where the transparent part starts: never inside the line once the reveal is complete. */
internal fun revealStop(fraction: Float): Float = if (fraction >= 1f) 1.01f else fraction.coerceAtLeast(0f)

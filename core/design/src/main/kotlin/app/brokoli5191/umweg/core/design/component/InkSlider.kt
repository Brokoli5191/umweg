package app.brokoli5191.umweg.core.design.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.brokoli5191.umweg.core.design.shape.toSmoothPath
import app.brokoli5191.umweg.core.design.text.rememberUiLocale
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import app.brokoli5191.umweg.core.design.theme.endAlign
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.launch

/**
 * A slider whose track is an ink line: almost straight at the start, it wobbles and then
 * curls the further it is pulled. The thumb rides on the line and snaps to [stops].
 *
 * The caller owns the value: a drag or tap that ends near another stop calls
 * [onSelectedStopChange], and the thumb settles on whatever [selectedStop] then is.
 *
 * @param stops snap points as positions along the track, rising from 0 to 1.
 * @param selectedStop index into [stops].
 * @param contentDescription names the control for accessibility services.
 * @param startLabel at the start of the line under the track, in lowercase like a button's
 *   label; [endLabel] at the other end. They keep [InkSliderDefaults.LabelGap] apart and a
 *   long [endLabel] wraps on its own side.
 * @param stopLabel the spoken value of a stop, e.g. "+30 %".
 * @param surface the colour of what the slider sits on: the ring that lifts the thumb off the
 *   line is drawn in it.
 */
@Composable
fun InkSlider(
    stops: List<Float>,
    selectedStop: Int,
    onSelectedStopChange: (Int) -> Unit,
    contentDescription: String,
    startLabel: String,
    endLabel: String,
    stopLabel: (Int) -> String,
    modifier: Modifier = Modifier,
    surface: Color = UmwegTheme.colors.paperRaised,
) {
    require(stops.size >= 2 && stops.first() == 0f && stops.last() == 1f && stops.zipWithNext().all { (a, b) -> a < b }) {
        "stops must rise from 0 to 1, got $stops"
    }
    val colors = UmwegTheme.colors
    val lastStop = stops.lastIndex
    val current by rememberUpdatedState(selectedStop.coerceIn(0, lastStop))
    val onChange by rememberUpdatedState(onSelectedStopChange)
    val position = remember { Animatable(stops[selectedStop.coerceIn(0, lastStop)]) }
    // Bumped when a gesture ends, so the thumb also settles when the caller keeps the value.
    var settle by remember { mutableIntStateOf(0) }
    LaunchedEffect(current, settle, stops) {
        position.animateTo(stops[current], spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMediumLow))
    }
    val scope = rememberCoroutineScope()
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    fun choose(stop: Int) {
        if (stop != current) onChange(stop)
        settle++
    }

    fun nearestStop(fraction: Float): Int = stops.indices.minBy { abs(stops[it] - fraction) }

    Column(modifier) {
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(InkSliderDefaults.Height)
                // The thumb at either end is close to the screen edge: a drag from there must not
                // become the back gesture. Does nothing below Android 10, which has no such API.
                .systemGestureExclusion()
                .semantics {
                    this.contentDescription = contentDescription
                    stateDescription = stopLabel(current)
                    progressBarRangeInfo = ProgressBarRangeInfo(
                        current = current.toFloat(),
                        range = 0f..lastStop.toFloat(),
                        steps = lastStop - 1,
                    )
                    setProgress { target ->
                        choose(target.roundToInt().coerceIn(0, lastStop))
                        true
                    }
                }
                .onKeyEvent { event ->
                    val forward = if (rtl) Key.DirectionLeft else Key.DirectionRight
                    val back = if (rtl) Key.DirectionRight else Key.DirectionLeft
                    val delta = when {
                        event.type != KeyEventType.KeyDown -> 0
                        event.key == forward -> 1
                        event.key == back -> -1
                        else -> 0
                    }
                    if (delta != 0) choose((current + delta).coerceIn(0, lastStop))
                    delta != 0
                }
                .focusable()
                .pointerInput(stops, rtl) {
                    val margin = InkSliderDefaults.EndMargin.toPx()
                    detectTapGestures { choose(nearestStop(trackFraction(it.x, size.width.toFloat(), margin, rtl))) }
                }
                .pointerInput(stops, rtl) {
                    val margin = InkSliderDefaults.EndMargin.toPx()
                    var fraction = 0f
                    detectHorizontalDragGestures(
                        onDragStart = {
                            fraction = trackFraction(it.x, size.width.toFloat(), margin, rtl)
                            scope.launch { position.snapTo(fraction) }
                        },
                        onDragEnd = { choose(nearestStop(fraction)) },
                        onDragCancel = { choose(nearestStop(fraction)) },
                    ) { change, _ ->
                        change.consume()
                        fraction = trackFraction(change.position.x, size.width.toFloat(), margin, rtl)
                        scope.launch { position.snapTo(fraction) }
                    }
                },
        ) {
            val margin = InkSliderDefaults.EndMargin.toPx()
            val width = size.width - 2 * margin
            val pull = position.value.coerceIn(0f, 1f)
            val track = InkTrack(
                width = width,
                turns = max(2, (width / InkSliderDefaults.Wavelength.toPx()).roundToInt()),
                curl = pull,
                jitter = InkSliderDefaults.Jitter.toPx(),
                seed = InkSliderDefaults.Seed,
            )

            fun place(p: Offset) = Offset(if (rtl) size.width - margin - p.x else margin + p.x, center.y + p.y)

            val line = track.points(TRACK_SAMPLES).map(::place).toSmoothPath(closed = false)
            drawPath(line, colors.ink, style = Stroke(InkSliderDefaults.LineWidth.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            for (stop in stops) drawCircle(colors.inkMuted, radius = 2.dp.toPx(), center = place(track.at(stop)))
            val thumb = place(track.at(pull))
            // A ring in the colour of the surface lifts the thumb off the line where a loop crosses it.
            drawCircle(surface, radius = 11.dp.toPx(), center = thumb)
            drawCircle(colors.pen, radius = 8.dp.toPx(), center = thumb)
        }
        // Lowercase, as the hand font's buttons and titles are (the UI language decides what that means).
        val locale = rememberUiLocale()
        // The slider says its value itself ("direct", "+15 %"), so these two are no focus stops of their own.
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 4.dp).clearAndSetSemantics {},
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(startLabel.lowercase(locale), style = MaterialTheme.typography.labelLarge, color = colors.inkMuted)
            // Takes what the start label leaves, less the gap: a long label wraps on its own side,
            // the layout's end (TextAlign.End would be the end of the label's own direction).
            Text(
                text = endLabel.lowercase(locale),
                modifier = Modifier.weight(1f, fill = false).padding(start = InkSliderDefaults.LabelGap),
                style = MaterialTheme.typography.labelLarge,
                color = colors.inkMuted,
                textAlign = LocalLayoutDirection.current.endAlign(),
            )
        }
    }
}

object InkSliderDefaults {
    val Height = 56.dp

    /** The least room between the two labels under the track. */
    val LabelGap = 16.dp

    /** Room at both ends for the thumb. */
    val EndMargin = 18.dp

    /** About one turn of the line per this much width. */
    val Wavelength = 84.dp
    val LineWidth = 2.2.dp
    val Jitter = 0.6.dp
    const val Seed = 7
}

private const val TRACK_SAMPLES = 160

private fun trackFraction(x: Float, width: Float, margin: Float, rtl: Boolean): Float {
    val f = ((x - margin) / (width - 2 * margin)).coerceIn(0f, 1f)
    return if (rtl) 1f - f else f
}

/**
 * The slider's line for a pull of [curl] (0..1) over [width] px, as offsets from the start
 * of its center line (y grows downward). It is a trochoid: a pen on an arm of a circle that
 * rolls [turns] times along the line, the arm growing with [curl]. Up to [CUSP_CURL] the
 * turns stay waves; beyond, they close into loops on top. The arm fades out toward both
 * ends, so the line starts and ends on the center line. A little seeded [jitter] keeps it
 * from being ruler-straight at 0.
 */
internal class InkTrack(
    private val width: Float,
    private val turns: Int,
    curl: Float,
    private val jitter: Float,
    seed: Int,
) {
    // The pen loops once it circles faster than the line moves on: arm > width / (2 pi turns).
    private val arm = curl.coerceIn(0f, 1f) / CUSP_CURL * width / (2f * PI.toFloat() * turns)
    private val phases = Random(seed).let { random -> FloatArray(2) { random.nextFloat() * 2f * PI.toFloat() } }

    fun at(u: Float): Offset {
        val t = u.coerceIn(0f, 1f)
        // Phase pi: the loops sit at the middle of each turn, not at the ends.
        val theta = 2f * PI.toFloat() * turns * t + PI.toFloat()
        val fade = smoothstep(t / FADE) * smoothstep((1f - t) / FADE)
        val noise = jitter * (sin(5f * PI.toFloat() * t + phases[0]) + 0.5f * sin(11f * PI.toFloat() * t + phases[1])) / 1.5f
        return Offset(
            x = width * t - arm * fade * sin(theta),
            y = -FLATTEN * arm * fade * cos(theta) + noise,
        )
    }

    fun points(count: Int): List<Offset> = List(count) { at(it / (count - 1f)) }

    companion object {
        /** The pull at which the waves turn into cusps. */
        const val CUSP_CURL = 0.625f
        private const val FADE = 0.12f
        private const val FLATTEN = 0.8f
    }
}

private fun smoothstep(x: Float): Float {
    val c = x.coerceIn(0f, 1f)
    return c * c * (3f - 2f * c)
}

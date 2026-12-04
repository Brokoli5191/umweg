package app.brokoli5191.umweg.core.design.shape

import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * A hand-drawn pill: a closed, slightly wobbly outline around the bounds instead of a
 * perfect stadium. The wobble comes from [seed], so the same seed draws the same line on
 * every recomposition. Use it to clip or fill; [handDrawnBorder] draws the ink line.
 */
@Immutable
class HandDrawnOutline(
    private val seed: Int,
    private val wobble: Dp = 1.2.dp,
    private val inset: Dp = 1.dp,
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val points = with(density) { handDrawnPillPoints(size, wobble.toPx(), inset.toPx(), seed, overshoot = 0f) }
        return Outline.Generic(points.toSmoothPath(closed = true))
    }

    override fun equals(other: Any?): Boolean =
        other is HandDrawnOutline && other.seed == seed && other.wobble == wobble && other.inset == inset

    override fun hashCode(): Int = (seed * 31 + wobble.hashCode()) * 31 + inset.hashCode()
}

/**
 * Draws a hand-drawn pill outline in [color] behind the content, like a fountain-pen line
 * that overshoots its start a little. Stable for a given [seed].
 */
fun Modifier.handDrawnBorder(
    color: Color,
    seed: Int,
    width: Dp = 1.6.dp,
    wobble: Dp = 1.2.dp,
): Modifier = drawWithCache {
    val strokeWidth = width.toPx()
    val points = handDrawnPillPoints(size, wobble.toPx(), inset = strokeWidth, seed = seed, overshoot = 0.05f)
    val path = points.toSmoothPath(closed = false)
    val stroke = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
    onDrawBehind { drawPath(path, color, style = stroke) }
}

/**
 * Points along a pill (stadium) inside [size], shifted along the normal by smooth,
 * periodic noise of at most [wobble] px. With [overshoot] > 0 the line runs that fraction
 * past its start and drifts outward, as a hand-drawn loop does.
 */
internal fun handDrawnPillPoints(size: Size, wobble: Float, inset: Float, seed: Int, overshoot: Float): List<Offset> {
    val left = inset + wobble
    val top = inset + wobble
    val right = max(left, size.width - inset - wobble)
    val bottom = max(top, size.height - inset - wobble)
    val radius = min(right - left, bottom - top) / 2f
    val straight = (right - left) - 2f * radius
    val arc = (PI * radius).toFloat()
    val perimeter = 2f * straight + 2f * arc
    if (perimeter <= 0f) return listOf(Offset(left, top))

    val random = Random(seed)
    // Three slow harmonics with random phase and weight: smooth and closed (periodic).
    val harmonics = listOf(2, 3, 5).map { k -> Triple(k, random.nextFloat() * 2f * PI.toFloat(), 0.4f + random.nextFloat() * 0.6f) }
    val norm = harmonics.sumOf { it.third.toDouble() }.toFloat()
    val start = random.nextFloat()

    val count = (perimeter / max(wobble * 6f, 6f)).toInt().coerceIn(16, 96)
    // A closed outline repeats no point; an overshooting line runs past its start.
    val last = if (overshoot > 0f) (count * (1f + overshoot)).toInt() else count - 1
    return (0..last).map { i ->
        val t = i.toFloat() / count
        val s = ((start + t) % 1f) * perimeter
        val (point, normal) = stadiumPoint(s, left, top, straight, radius, arc)
        val theta = 2f * PI.toFloat() * (start + t)
        var offset = harmonics.sumOf { (k, phase, weight) -> (weight * sin(k * theta + phase)).toDouble() }.toFloat() / norm * wobble
        if (t > 1f) offset += (t - 1f) / overshoot * wobble
        Offset(point.x + normal.x * offset, point.y + normal.y * offset)
    }
}

/** The point at arc length [s] clockwise from the top-left end of the top edge, and its outward normal. */
private fun stadiumPoint(s: Float, left: Float, top: Float, straight: Float, radius: Float, arc: Float): Pair<Offset, Offset> {
    val cxLeft = left + radius
    val cxRight = left + radius + straight
    val cy = top + radius
    return when {
        s < straight -> Offset(cxLeft + s, top) to Offset(0f, -1f)
        s < straight + arc -> {
            val a = (-PI / 2 + (s - straight) / radius).toFloat()
            Offset(cxRight + radius * cos(a), cy + radius * sin(a)) to Offset(cos(a), sin(a))
        }
        s < 2 * straight + arc -> Offset(cxRight - (s - straight - arc), top + 2 * radius) to Offset(0f, 1f)
        else -> {
            val a = (PI / 2 + (s - 2 * straight - arc) / radius).toFloat()
            Offset(cxLeft + radius * cos(a), cy + radius * sin(a)) to Offset(cos(a), sin(a))
        }
    }
}

/** A smooth curve through the points (Catmull-Rom as cubic Béziers). */
internal fun List<Offset>.toSmoothPath(closed: Boolean): Path {
    val path = Path()
    if (isEmpty()) return path
    path.moveTo(first().x, first().y)
    val n = size
    val last = if (closed) n else n - 1
    for (i in 0 until last) {
        val p0 = this[if (closed) (i - 1 + n) % n else max(i - 1, 0)]
        val p1 = this[i % n]
        val p2 = this[if (closed) (i + 1) % n else min(i + 1, n - 1)]
        val p3 = this[if (closed) (i + 2) % n else min(i + 2, n - 1)]
        path.cubicTo(
            p1.x + (p2.x - p0.x) / 6f, p1.y + (p2.y - p0.y) / 6f,
            p2.x - (p3.x - p1.x) / 6f, p2.y - (p3.y - p1.y) / 6f,
            p2.x, p2.y,
        )
    }
    if (closed) path.close()
    return path
}

package app.brokoli5191.umweg.core.design.text

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.util.fastForEachIndexed
import app.brokoli5191.umweg.core.design.R

/**
 * Parts of one line of text ("3,4 km", "41 min", "direct"), joined by a separator when they fit
 * on one line and set as blocks without it when they do not: a line holds as many parts as fit,
 * and none begins or ends with the separator (a "·" left dangling at a line's end says nothing).
 * A part wider than the line wraps within it, as text does.
 *
 * The separator is the `parts_separator` resource, set in the text's own style. Screen readers
 * get the parts joined by it, as one text. Blank parts are left out, and with none left nothing
 * is drawn or read. The parts and separators of a line share their first baseline, whatever
 * fonts they fall back to.
 *
 * @param maxLines the most lines of each part.
 */
@Composable
fun PartsText(
    parts: List<String>,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
) {
    val separator = stringResource(R.string.parts_separator)
    val shown = parts.filter { it.isNotBlank() }
    Layout(
        content = {
            for (part in shown) DataText(part.breakableAtHyphens(), style = style, color = color, maxLines = maxLines, overflow = overflow)
            repeat(shown.size - 1) { Text(separator, style = style, color = color, maxLines = 1) }
        },
        modifier = modifier.clearAndSetSemantics { if (shown.isNotEmpty()) text = AnnotatedString(shown.joinToString(separator)) },
        measurePolicy = PartsPolicy(shown.size),
    )
}

private class PartsPolicy(private val partCount: Int) : MeasurePolicy {
    override fun MeasureScope.measure(measurables: List<Measurable>, constraints: Constraints): MeasureResult {
        if (partCount == 0) return layout(constraints.minWidth, constraints.minHeight) {}
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val parts = measurables.take(partCount).map { it.measure(loose) }
        val separators = measurables.drop(partCount).map { it.measure(loose) }
        val separatorWidth = separators.firstOrNull()?.width ?: 0
        val lines = breakIntoLines(parts.map { it.width }, separatorWidth, loose.maxWidth)
        val width = constraints.constrainWidth(lines.maxOf { it.width })
        // Each line's parts share a first baseline: its height is the tallest ascent plus the tallest descent.
        val ascents = lines.map { line -> line.range.maxOf { parts[it].baseline } }
        val heights = lines.mapIndexed { row, line -> ascents[row] + line.range.maxOf { parts[it].height - parts[it].baseline } }
        val height = constraints.constrainHeight(heights.sum())
        return layout(width, height) {
            var y = 0
            lines.fastForEachIndexed { row, line ->
                var x = 0
                for (index in line.range) {
                    if (index > line.range.first) {
                        val separator = separators[index - 1]
                        separator.placeRelative(x, y + ascents[row] - separator.baseline)
                        x += separator.width
                    }
                    parts[index].placeRelative(x, y + ascents[row] - parts[index].baseline)
                    x += parts[index].width
                }
                y += heights[row]
            }
        }
    }

    private val Placeable.baseline: Int get() = this[FirstBaseline].takeIf { it != AlignmentLine.Unspecified } ?: height

    // The narrowest: every part alone on a line. The widest: all on one, with the separators.
    override fun IntrinsicMeasureScope.minIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int =
        measurables.take(partCount).maxOfOrNull { it.minIntrinsicWidth(height) } ?: 0

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int =
        measurables.sumOf { it.maxIntrinsicWidth(height) }

    // The parts broken into lines as the measure does, each as tall as its tallest part at the width it gets.
    // Baselines are not known to intrinsics, so a line mixing fonts can measure a little shorter here than it is laid out:
    // the laid-out line is the largest ascent plus the largest descent, which is at least the tallest part's height.
    override fun IntrinsicMeasureScope.minIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int =
        linesHeight(measurables, width)

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int =
        linesHeight(measurables, width)

    private fun linesHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int {
        if (partCount == 0) return 0
        val parts = measurables.take(partCount)
        val widths = parts.map { minOf(it.maxIntrinsicWidth(Constraints.Infinity), width) }
        val separatorWidth = measurables.getOrNull(partCount)?.maxIntrinsicWidth(Constraints.Infinity) ?: 0
        return breakIntoLines(widths, separatorWidth, width).sumOf { line ->
            line.range.maxOf { parts[it].minIntrinsicHeight(widths[it]) }
        }
    }
}

/** The parts [range] of one line and the line's [width], separators between its parts counted. */
internal class PartsLine(val range: IntRange, val width: Int)

/**
 * Greedy line breaking of parts of the given [widths], [separator] wide between two on a line, into
 * lines no wider than [maxWidth] (a part alone on its line may be wider). Never a separator at a
 * line's start or end: it only ever stands between two parts of one line.
 */
internal fun breakIntoLines(widths: List<Int>, separator: Int, maxWidth: Int): List<PartsLine> {
    val lines = mutableListOf<PartsLine>()
    var first = 0
    var width = 0
    for (index in widths.indices) {
        if (index == first) {
            width = widths[index]
            continue
        }
        val joined = width + separator + widths[index]
        if (joined <= maxWidth) {
            width = joined
        } else {
            lines += PartsLine(first until index, width)
            first = index
            width = widths[index]
        }
    }
    lines += PartsLine(first until widths.size, width)
    return lines
}

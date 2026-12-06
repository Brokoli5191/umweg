package app.brokoli5191.umweg.core.design.text

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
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
 * get the parts joined by it, as one text.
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
    Layout(
        content = {
            for (part in parts) Text(part.breakableAtHyphens(), style = style, color = color, maxLines = maxLines, overflow = overflow)
            repeat(parts.size - 1) { Text(separator, style = style, color = color, maxLines = 1) }
        },
        modifier = modifier.clearAndSetSemantics { text = AnnotatedString(parts.joinToString(separator)) },
        measurePolicy = PartsPolicy(parts.size),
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
        val heights = lines.map { line -> line.range.maxOf { parts[it].height } }
        val height = constraints.constrainHeight(heights.sum())
        return layout(width, height) {
            var y = 0
            lines.fastForEachIndexed { row, line ->
                var x = 0
                for (index in line.range) {
                    if (index > line.range.first) {
                        // The separator between two parts of one line, centered on the line's tallest part.
                        val separator = separators[index - 1]
                        separator.placeRelative(x, y + (heights[row] - separator.height) / 2)
                        x += separator.width
                    }
                    parts[index].placeRelative(x, y)
                    x += parts[index].width
                }
                y += heights[row]
            }
        }
    }

    // The narrowest: every part alone on a line. The widest: all on one, with the separators.
    override fun IntrinsicMeasureScope.minIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int =
        measurables.take(partCount).maxOfOrNull { it.minIntrinsicWidth(height) } ?: 0

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int =
        measurables.sumOf { it.maxIntrinsicWidth(height) }

    override fun IntrinsicMeasureScope.minIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int =
        measurables.take(partCount).maxOfOrNull { it.minIntrinsicHeight(width) } ?: 0

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int =
        measurables.take(partCount).sumOf { it.maxIntrinsicHeight(width) }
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

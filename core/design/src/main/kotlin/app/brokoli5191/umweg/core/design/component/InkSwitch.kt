package app.brokoli5191.umweg.core.design.component

import android.content.res.Configuration
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.brokoli5191.umweg.core.design.shape.handDrawnPillPoints
import app.brokoli5191.umweg.core.design.shape.toSmoothPath
import app.brokoli5191.umweg.core.design.theme.Palette
import app.brokoli5191.umweg.core.design.theme.UmwegTheme

/**
 * The mark of a switch, drawn by hand: a pill outlined like
 * [handDrawnBorder][app.brokoli5191.umweg.core.design.shape.handDrawnBorder] with a dot that sits
 * at its start as an open ring of muted ink when off, and slides to its end, filled with pen,
 * when [checked]. Ring or dot, start or end: off and on differ in more than their color.
 * [seed] fixes the wobble.
 *
 * Only the mark, like Material's Switch without an onCheckedChange: the row it sits in is the
 * switch, toggleable with Role.Switch, and says whether it is on.
 */
@Composable
fun InkSwitch(checked: Boolean, modifier: Modifier = Modifier, seed: Int = INK_SWITCH_SEED) {
    val colors = UmwegTheme.colors
    val color = if (checked) colors.pen else colors.inkMuted
    val position by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMediumLow),
        label = "ink switch",
    )
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Canvas(modifier.size(InkSwitchWidth, InkSwitchHeight)) {
        val stroke = InkSwitchLine.toPx()
        val wobble = InkSwitchWobble.toPx()
        val track = handDrawnPillPoints(size, wobble, inset = stroke, seed = seed, overshoot = 0.05f)
        val line = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawPath(track.toSmoothPath(closed = false), color, style = line)

        val thumb = InkSwitchThumb.toPx()
        // The thumb's centre runs between the two round ends of the track.
        val reach = size.height / 2
        val along = if (rtl) 1f - position else position
        val center = Offset(reach + (size.width - 2 * reach) * along, size.height / 2)
        val blob = handDrawnPillPoints(Size(thumb, thumb), wobble / 2, inset = 0f, seed = seed + 1, overshoot = 0f)
            .map { it + center - Offset(thumb / 2, thumb / 2) }
            .toSmoothPath(closed = true)
        if (checked) drawPath(blob, color) else drawPath(blob, color, style = line)
    }
}

/** Material's switch track: 52 × 32 dp. */
private val InkSwitchWidth = 52.dp
private val InkSwitchHeight = 32.dp
private val InkSwitchThumb = 18.dp
private val InkSwitchLine = 1.6.dp
private val InkSwitchWobble = 1.dp
private const val INK_SWITCH_SEED = 31

@Preview(name = "ink switch, paper", showBackground = true)
@Composable
private fun InkSwitchPaperPreview() = InkSwitchPreview(Palette.Light)

@Preview(name = "ink switch, night", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun InkSwitchNightPreview() = InkSwitchPreview(Palette.Dark)

@Preview(name = "ink switch, grey", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun InkSwitchGreyPreview() = InkSwitchPreview(Palette.Grey)

@Preview(name = "ink switch, grey, rtl", showBackground = true, locale = "ar", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun InkSwitchGreyRtlPreview() = InkSwitchPreview(Palette.Grey)

@Composable
private fun InkSwitchPreview(palette: Palette) {
    UmwegTheme(palette) {
        Row(
            Modifier.background(UmwegTheme.colors.paper).padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            InkSwitch(checked = true)
            InkSwitch(checked = false)
        }
    }
}

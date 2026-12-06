package app.brokoli5191.umweg.core.design.component

import android.content.res.Configuration
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.brokoli5191.umweg.core.design.shape.handDrawnPillPoints
import app.brokoli5191.umweg.core.design.shape.toSmoothPath
import app.brokoli5191.umweg.core.design.theme.Palette
import app.brokoli5191.umweg.core.design.theme.UmwegTheme

/**
 * The mark of a radio button, drawn by hand: a ring of muted ink that overshoots its start, as
 * [handDrawnBorder][app.brokoli5191.umweg.core.design.shape.handDrawnBorder] does, in pen with a
 * pen dot inside when [selected]. [seed] fixes the wobble.
 *
 * Only the mark, like Material's RadioButton without an onClick: the row it sits in is the radio
 * button, selectable with Role.RadioButton, and says whether it is selected.
 */
@Composable
fun InkRadio(selected: Boolean, modifier: Modifier = Modifier, seed: Int = INK_RADIO_SEED) {
    val colors = UmwegTheme.colors
    val color = if (selected) colors.pen else colors.inkMuted
    Canvas(modifier.size(InkRadioSize)) {
        val stroke = InkRadioLine.toPx()
        val ring = handDrawnPillPoints(size, InkRadioWobble.toPx(), inset = InkRadioPadding.toPx() + stroke / 2, seed = seed, overshoot = 0.05f)
        drawPath(ring.toSmoothPath(closed = false), color, style = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
        if (selected) {
            val inset = (size.minDimension - InkRadioDot.toPx()) / 2
            val dot = handDrawnPillPoints(size, InkRadioWobble.toPx() / 2, inset = inset, seed = seed + 1, overshoot = 0f)
            drawPath(dot.toSmoothPath(closed = true), color)
        }
    }
}

/** As much room as Material's radio button takes without a touch target of its own. */
private val InkRadioSize = 24.dp
private val InkRadioPadding = 1.dp
private val InkRadioLine = 1.8.dp
private val InkRadioWobble = 0.8.dp
private val InkRadioDot = 10.dp
private const val INK_RADIO_SEED = 23

@Preview(name = "ink radio, paper", showBackground = true)
@Composable
private fun InkRadioPaperPreview() = InkRadioPreview(Palette.Light)

@Preview(name = "ink radio, night", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun InkRadioNightPreview() = InkRadioPreview(Palette.Dark)

@Preview(name = "ink radio, grey", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun InkRadioGreyPreview() = InkRadioPreview(Palette.Grey)

@Composable
private fun InkRadioPreview(palette: Palette) {
    UmwegTheme(palette) {
        Row(
            Modifier.background(UmwegTheme.colors.paper).padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            InkRadio(selected = true)
            InkRadio(selected = false)
            InkRadio(selected = false, seed = 24)
        }
    }
}

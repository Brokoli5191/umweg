package app.brokoli5191.umweg.core.design.component

import androidx.compose.foundation.IndicationNodeFactory
import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.Interaction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.LayoutAwareModifierNode
import androidx.compose.ui.node.requireDensity
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.brokoli5191.umweg.core.design.glyph.Glyph
import app.brokoli5191.umweg.core.design.glyph.GlyphIcon
import app.brokoli5191.umweg.core.design.shape.handDrawnPillPoints
import app.brokoli5191.umweg.core.design.shape.toSmoothPath
import app.brokoli5191.umweg.core.design.theme.Palette
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import kotlinx.coroutines.launch

/**
 * The press feedback of the controls that draw their own focus ring ([inkFocusRing]): the theme's
 * ripple without its focus ring, which is a rectangle and would paint over the pen line.
 */
val InkPressIndication: IndicationNodeFactory = ripple(enableFocusIndication = false)

/** The outline a focus ring follows. */
sealed interface InkFocusShape {
    /** The hand-drawn pill of [HandDrawnOutline][app.brokoli5191.umweg.core.design.shape.HandDrawnOutline] with this seed. */
    data class Pill(val seed: Int) : InkFocusShape

    /** A circle that fills the control. */
    data object Circle : InkFocusShape
}

/**
 * Keyboard and D-pad focus for a control with a pen line: an [color] ink line that follows
 * [shape] just outside the control's bounds, and so outside the pen line, which it neither covers
 * nor thins. Draws in front of the control and past its bounds, so put it before any `clip`.
 * Use the same [interactionSource] for the control's `clickable`, `selectable` or `toggleable`,
 * with [InkPressIndication] as its indication.
 *
 * When the control gets the focus, its bounds grown by [InkFocusRingOutset] are brought into view,
 * so that a scrolling area, which clips at its viewport, shows the whole ring and not only the
 * control. A control at the very end of a scrolling area's content has nothing to scroll to: leave
 * [InkFocusRingOutset] and a little more of room after it.
 */
fun Modifier.inkFocusRing(interactionSource: InteractionSource, color: Color, shape: InkFocusShape): Modifier {
    val inView = BringIntoViewRequester()
    return this.bringIntoViewRequester(inView) then InkFocusRingElement(interactionSource, color, shape, inView)
}

private val RingWidth = 2.dp
private val PillWobble = 1.2.dp

/** How far outside the bounds the ring's centre line runs. */
private val RingOffset = 1.dp

/** How far past a control's bounds its focus ring reaches, at most: the room it needs round it. */
val InkFocusRingOutset: Dp = RingOffset + PillWobble + RingWidth / 2

private data class InkFocusRingElement(
    val interactionSource: InteractionSource,
    val color: Color,
    val shape: InkFocusShape,
    val inView: BringIntoViewRequester,
) : ModifierNodeElement<InkFocusRingNode>() {
    override fun create() = InkFocusRingNode(interactionSource, color, shape, inView)

    override fun update(node: InkFocusRingNode) = node.update(interactionSource, color, shape, inView)

    override fun InspectorInfo.inspectableProperties() {
        name = "inkFocusRing"
        properties["color"] = color
        properties["shape"] = shape
    }
}

private class InkFocusRingNode(
    private var interactionSource: InteractionSource,
    private var color: Color,
    private var shape: InkFocusShape,
    private var inView: BringIntoViewRequester,
) : Modifier.Node(), DrawModifierNode, LayoutAwareModifierNode {
    private var focused = false
    private var bounds = IntSize.Zero

    override fun onRemeasured(size: IntSize) {
        bounds = size
    }

    override fun onAttach() = collect()

    fun update(interactionSource: InteractionSource, color: Color, shape: InkFocusShape, inView: BringIntoViewRequester) {
        val sourceChanged = this.interactionSource != interactionSource
        this.interactionSource = interactionSource
        this.inView = inView
        this.color = color
        this.shape = shape
        if (sourceChanged) {
            focused = false
            collect()
        }
        invalidateDraw()
    }

    private fun collect() {
        val source = interactionSource
        coroutineScope.launch {
            val focuses = mutableListOf<FocusInteraction.Focus>()
            source.interactions.collect { interaction: Interaction ->
                when (interaction) {
                    is FocusInteraction.Focus -> focuses.add(interaction)
                    is FocusInteraction.Unfocus -> focuses.remove(interaction.focus)
                }
                val now = focuses.isNotEmpty()
                if (now != focused) {
                    focused = now
                    invalidateDraw()
                    if (now) showWholeRing()
                }
            }
        }
    }

    /** The control's bounds and the room its ring needs, into view in every scrolling area round it. */
    private fun showWholeRing() {
        if (!node.isAttached) return
        val size = bounds
        val outset = with(requireDensity()) { InkFocusRingOutset.toPx() }
        val ring = Rect(-outset, -outset, size.width + outset, size.height + outset)
        coroutineScope.launch { inView.bringIntoView(ring) }
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        if (!focused) return
        val width = RingWidth.toPx()
        val offset = RingOffset.toPx()
        val stroke = Stroke(width = width, cap = StrokeCap.Round, join = StrokeJoin.Round)
        when (val shape = shape) {
            is InkFocusShape.Pill -> {
                // The pen line's own outline, moved out: same wobble, so the two run in parallel.
                val wobble = PillWobble.toPx()
                val points = handDrawnPillPoints(size, wobble, inset = -offset - wobble, seed = shape.seed, overshoot = 0f)
                drawPath(points.toSmoothPath(closed = true), color, style = stroke)
            }
            InkFocusShape.Circle ->
                drawCircle(color, radius = size.minDimension / 2f + offset, center = Offset(size.width / 2f, size.height / 2f), style = stroke)
        }
    }
}

@Preview(name = "focus ring, paper", showBackground = true)
@Composable
private fun InkFocusPaperPreview() = InkFocusPreview(Palette.Light)

@Preview(name = "focus ring, night", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun InkFocusNightPreview() = InkFocusPreview(Palette.Dark)

@Preview(name = "focus ring, grey", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun InkFocusGreyPreview() = InkFocusPreview(Palette.Grey)

/** A button and a round control with the focus on, and the same two without it. */
@Composable
private fun InkFocusPreview(palette: Palette) {
    UmwegTheme(palette) {
        val focused = remember { MutableInteractionSource() }
        LaunchedEffect(focused) { focused.emit(FocusInteraction.Focus()) }
        Column(Modifier.background(UmwegTheme.colors.paper).padding(24.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.CenterVertically) {
                InkButton("focused", onClick = {}, seed = 7, interactionSource = focused)
                InkButton("not focused", onClick = {}, seed = 11)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                for (source in listOf(focused, null)) {
                    Box(
                        Modifier
                            .size(48.dp)
                            .then(if (source != null) Modifier.inkFocusRing(source, UmwegTheme.colors.ink, InkFocusShape.Circle) else Modifier)
                            .clip(CircleShape)
                            .background(UmwegTheme.colors.paperRaised)
                            .border(1.dp, UmwegTheme.colors.hairline, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        GlyphIcon(Glyph.UiEye, contentDescription = null, tint = UmwegTheme.colors.pen)
                    }
                }
            }
        }
    }
}

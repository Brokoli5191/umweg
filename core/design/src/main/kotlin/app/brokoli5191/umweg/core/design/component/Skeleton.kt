package app.brokoli5191.umweg.core.design.component

import android.animation.ValueAnimator
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import kotlinx.coroutines.delay

/**
 * Whether a skeleton should stand in for content that is [loading]: only once the load has
 * taken [SKELETON_DELAY_MILLIS], so a fast load shows the content without a flash of grey
 * first, and never once it is done. [immediate] shows it at once, for content that takes the
 * place of a skeleton already shown; previews and the gallery show it at once too.
 */
@Composable
fun rememberSkeletonShown(loading: Boolean, immediate: Boolean = false): Boolean {
    val atOnce = immediate || LocalInspectionMode.current
    var shown by remember { mutableStateOf(loading && atOnce) }
    LaunchedEffect(loading, atOnce) {
        if (!loading) {
            shown = false
            return@LaunchedEffect
        }
        if (!atOnce) delay(SKELETON_DELAY_MILLIS)
        shown = true
    }
    return shown && loading
}

/**
 * The status of a skeleton for screen readers: the shapes inside are no content, so the
 * container says what is coming ([status], the screen's own "Looking…") and says it again when it
 * appears, politely.
 */
fun Modifier.skeletonStatus(status: String): Modifier = clearAndSetSemantics {
    contentDescription = status
    liveRegion = LiveRegionMode.Polite
}

/**
 * A placeholder block in the shape of the content to come (a picture, a button), filled with
 * faint ink that breathes slowly. Size it with [modifier].
 */
@Composable
fun SkeletonBlock(modifier: Modifier = Modifier, shape: Shape = RoundedCornerShape(LineCorner)) {
    val alpha = skeletonAlpha()
    val ink = UmwegTheme.colors.ink
    Box(
        modifier.drawBehind {
            drawOutline(shape.createOutline(size, layoutDirection, this), ink.copy(alpha = alpha.value))
        },
    )
}

/**
 * A placeholder for one line of text in [style]: as tall as its line, with a bar as tall as
 * its letters, over [fraction] of the width.
 */
@Composable
fun SkeletonLine(style: TextStyle, fraction: Float, modifier: Modifier = Modifier) {
    val alpha = skeletonAlpha()
    val ink = UmwegTheme.colors.ink
    val density = LocalDensity.current
    val lineHeight = with(density) { (if (style.lineHeight.isSpecified) style.lineHeight else style.fontSize * 1.4f).toDp() }
    Box(
        modifier
            .fillMaxWidth(fraction)
            .height(lineHeight)
            .drawBehind {
                val bar = (style.fontSize.toPx() * BarShare).coerceAtMost(size.height)
                val corner = LineCorner.toPx()
                drawRoundRect(
                    color = ink.copy(alpha = alpha.value),
                    topLeft = Offset(0f, (size.height - bar) / 2),
                    size = Size(size.width, bar),
                    cornerRadius = CornerRadius(corner, corner),
                )
            },
    )
}

/**
 * The ink's alpha, read where it is drawn so the pulse redraws without recomposing. It holds
 * still with the system's animations off (docs/SPEC.md, section 2, "Motion"; an infinite
 * transition has no end to jump to) and in previews and the gallery, which wait for a still
 * picture.
 */
@Composable
private fun skeletonAlpha(): State<Float> {
    val still = LocalInspectionMode.current || !ValueAnimator.areAnimatorsEnabled()
    if (still) return remember { mutableStateOf(STILL_ALPHA) }
    return rememberInfiniteTransition(label = "skeleton").animateFloat(
        initialValue = LOW_ALPHA,
        targetValue = HIGH_ALPHA,
        animationSpec = infiniteRepeatable(tween(PULSE_MILLIS, easing = LinearEasing), RepeatMode.Reverse),
        label = "skeleton alpha",
    )
}

/**
 * How long a load runs before its skeleton appears: past the 100 ms a change still feels
 * instant, short of the second after which a blank space reads as stuck.
 */
const val SKELETON_DELAY_MILLIS = 150L

/** The ink's alpha: faint enough not to pass for a disabled control, on paper and on raised paper. */
internal const val LOW_ALPHA = 0.07f
internal const val HIGH_ALPHA = 0.13f
internal const val STILL_ALPHA = 0.10f

/** One way of the pulse: slow, like breathing, not a shimmer. */
private const val PULSE_MILLIS = 1_000

/** A text line's bar against its font size: about the height of its letters. */
private const val BarShare = 0.8f
private val LineCorner = 4.dp

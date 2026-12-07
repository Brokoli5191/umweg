package app.brokoli5191.umweg.core.design.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.brokoli5191.umweg.core.design.shape.HandDrawnOutline
import app.brokoli5191.umweg.core.design.shape.handDrawnBorder
import app.brokoli5191.umweg.core.design.text.rememberUiLocale
import app.brokoli5191.umweg.core.design.theme.UmwegTheme

/**
 * A button as an ink-outline pill: a hand-drawn line around a lowercase label in the hand
 * font (docs/SPEC.md, section 2). [seed] fixes the wobble of the line. Keyboard focus draws an
 * ink ring round the pill ([inkFocusRing]).
 */
@Composable
fun InkButton(
    text: String,
    onClick: () -> Unit,
    seed: Int,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    interactionSource: MutableInteractionSource? = null,
) {
    val colors = UmwegTheme.colors
    val shape = remember(seed) { HandDrawnOutline(seed) }
    val locale = rememberUiLocale()
    val tint = if (enabled) colors.pen else colors.inkMuted
    val interactions = interactionSource ?: remember { MutableInteractionSource() }
    Box(
        modifier
            .defaultMinSize(minWidth = 64.dp, minHeight = 48.dp)
            // The line and the focus ring are drawn outside the clip, which only bounds the ripple.
            .inkFocusRing(interactions, colors.ink, InkFocusShape.Pill(seed))
            .handDrawnBorder(tint, seed)
            .clip(shape)
            .clickable(interactionSource = interactions, indication = InkPressIndication, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text.lowercase(locale), style = MaterialTheme.typography.labelLarge, color = tint, maxLines = 1)
    }
}

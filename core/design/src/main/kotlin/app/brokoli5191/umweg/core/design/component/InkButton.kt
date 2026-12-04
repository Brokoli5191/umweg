package app.brokoli5191.umweg.core.design.component

import androidx.compose.foundation.clickable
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.brokoli5191.umweg.core.design.shape.HandDrawnOutline
import app.brokoli5191.umweg.core.design.shape.handDrawnBorder
import app.brokoli5191.umweg.core.design.theme.UmwegTheme

/**
 * A button as an ink-outline pill: a hand-drawn line around a lowercase label in the title
 * font (docs/SPEC.md, section 2). [seed] fixes the wobble of the line.
 */
@Composable
fun InkButton(
    text: String,
    onClick: () -> Unit,
    seed: Int,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = UmwegTheme.colors
    val shape = remember(seed) { HandDrawnOutline(seed) }
    val locale = LocalConfiguration.current.locales[0]
    val tint = if (enabled) colors.pen else colors.inkMuted
    Box(
        modifier
            .defaultMinSize(minWidth = 64.dp, minHeight = 48.dp)
            // The line is drawn outside the clip, which only bounds the ripple.
            .handDrawnBorder(tint, seed)
            .clip(shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text.lowercase(locale), style = MaterialTheme.typography.labelLarge, color = tint, maxLines = 1)
    }
}

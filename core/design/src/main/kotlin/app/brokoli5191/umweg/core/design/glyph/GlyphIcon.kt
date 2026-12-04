package app.brokoli5191.umweg.core.design.glyph

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import app.brokoli5191.umweg.core.design.theme.UmwegTheme

/** A [Glyph], tinted with the pen color unless told otherwise. */
@Composable
fun GlyphIcon(
    glyph: Glyph,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = UmwegTheme.colors.pen,
    size: Dp = glyph.size,
) {
    Icon(
        painter = painterResource(glyph.drawable),
        contentDescription = contentDescription,
        modifier = modifier.size(size),
        tint = tint,
    )
}

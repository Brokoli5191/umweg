package app.brokoli5191.umweg.debug

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.brokoli5191.umweg.R
import app.brokoli5191.umweg.core.design.glyph.Glyph
import app.brokoli5191.umweg.core.design.glyph.GlyphDefaults
import app.brokoli5191.umweg.core.design.glyph.GlyphIcon
import app.brokoli5191.umweg.core.design.text.HandTitle
import app.brokoli5191.umweg.core.design.theme.Palette
import app.brokoli5191.umweg.core.design.theme.UmwegTheme

/**
 * Every glyph from design/glyphs/, on paper, at night and in grey: at its size (1×), at twice
 * that, at map-marker size, all pen-tinted, and once in ink. Each part sets its own theme; the
 * surrounding [UmwegTheme] only colors the margins.
 */
@Composable
internal fun GlyphSheet(modifier: Modifier = Modifier) {
    LazyColumn(
        modifier.fillMaxSize().background(UmwegTheme.colors.paper),
        contentPadding = WindowInsets.safeDrawing.asPaddingValues(),
    ) {
        for (palette in Palette.entries) {
            item(key = "header-$palette") {
                UmwegTheme(palette) { Header(palette) }
            }
            items(Glyph.entries, key = { "${it.name}-$palette" }) { glyph ->
                UmwegTheme(palette) { GlyphRow(glyph) }
            }
        }
    }
}

@Composable
private fun Header(palette: Palette) {
    val colors = UmwegTheme.colors
    Row(
        Modifier.fillMaxWidth().background(colors.paper).padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 8.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        HandTitle(
            stringResource(
                when (palette) {
                    Palette.Light -> R.string.debug_glyph_sheet_paper
                    Palette.Dark -> R.string.debug_glyph_sheet_night
                    Palette.Grey -> R.string.debug_glyph_sheet_grey
                },
            ),
            Modifier.weight(1f),
        )
        for ((label, width) in listOf(
            R.string.debug_glyph_sheet_1x to SMALL_CELL,
            R.string.debug_glyph_sheet_2x to LARGE_CELL,
            R.string.debug_glyph_sheet_marker to SMALL_CELL,
            R.string.debug_glyph_sheet_ink to SMALL_CELL,
        )) {
            Text(
                stringResource(label),
                Modifier.width(width).padding(start = CELL_GAP),
                style = MaterialTheme.typography.labelSmall,
                color = colors.inkMuted,
            )
        }
    }
}

@Composable
private fun GlyphRow(glyph: Glyph) {
    val colors = UmwegTheme.colors
    val name = LocalResources.current.getResourceEntryName(glyph.drawable)
    Row(
        Modifier.fillMaxWidth().background(colors.paper).padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            name,
            Modifier.weight(1f),
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            color = colors.inkMuted,
        )
        Cell(SMALL_CELL) { GlyphIcon(glyph, contentDescription = null) }
        Cell(LARGE_CELL) { GlyphIcon(glyph, contentDescription = null, size = glyph.size * 2) }
        Cell(SMALL_CELL) { GlyphIcon(glyph, contentDescription = null, size = GlyphDefaults.MapMarkerSize) }
        Cell(SMALL_CELL) { GlyphIcon(glyph, contentDescription = null, tint = colors.ink) }
    }
}

@Composable
private fun Cell(width: Dp, content: @Composable () -> Unit) {
    Box(Modifier.width(width).padding(start = CELL_GAP), contentAlignment = Alignment.CenterStart) { content() }
}

private val CELL_GAP = 12.dp
private val SMALL_CELL = 32.dp + CELL_GAP
private val LARGE_CELL = 64.dp + CELL_GAP

@Preview(name = "glyph sheet", heightDp = 3600)
@Composable
private fun GlyphSheetPreview() {
    UmwegTheme(Palette.Light) { GlyphSheet() }
}

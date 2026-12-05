package app.brokoli5191.umweg.core.design.map

import androidx.compose.ui.graphics.Color
import app.brokoli5191.umweg.core.design.theme.UmwegColors

/**
 * The colors of the basemap attribution, which sits straight over the tiles, whatever they
 * show there: ink on paper at [BACKDROP_ALPHA], so a park or the water behind it moves the
 * background by a tenth or so and the text stays above 4.5:1 (ContrastTest checks it against
 * the colors of both map styles).
 */
internal object MapAttributionColors {
    /** How much of the paper covers the tiles behind the text. */
    const val BACKDROP_ALPHA = 0.85f

    fun text(colors: UmwegColors): Color = colors.ink

    fun backdrop(colors: UmwegColors): Color = colors.paper.copy(alpha = BACKDROP_ALPHA)
}

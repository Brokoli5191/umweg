package app.brokoli5191.umweg.core.design.theme

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * MapLibre's attribution list is written in the pen of the look (the app's `color/maplibre_blue`
 * takes the theme's `umwegPen`; the app's AttributionListColorTest inflates it in every theme).
 * Each pen must be readable on the dialog of its look.
 */
class MapLibreColorsTest {
    @Test
    fun theListIsReadableOnTheDialogOfEveryLook() {
        val lists = mapOf(
            "light" to (LightUmwegColors.pen to LightUmwegColors.paperRaised),
            "dark" to (DarkUmwegColors.pen to DarkUmwegColors.paperRaised),
            "grey" to (GreyUmwegColors.pen to GreyUmwegColors.paperRaised),
        )
        for ((look, colors) in lists) {
            val ratio = ContrastTest.contrast(colors.first, colors.second)
            assertTrue("the attribution list in $look: %.2f:1".format(ratio), ratio >= 4.5)
        }
    }
}

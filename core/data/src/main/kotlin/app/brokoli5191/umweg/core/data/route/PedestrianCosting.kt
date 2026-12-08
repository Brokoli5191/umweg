package app.brokoli5191.umweg.core.data.route

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Options of Valhalla's `pedestrian` costing, sent with every walk, the direct one included
 * (docs/DATA_SOURCES.md). The defaults lean a walk towards footpaths and living streets: through
 * a park or a courtyard where that costs little, rather than along a street. Valhalla has no
 * option against big roads for pedestrians.
 *
 * @property walkwayFactor multiplies the cost of footways: `highway=footway` that is neither a
 *   sidewalk nor a crossing. Valhalla gives `highway=pedestrian` and `highway=path` uses of
 *   their own, which it does not reach (Valhalla 3.9.3-abbd278, the version FOSSGIS runs). Below
 *   1 favours footways; Valhalla's default is 1.
 * @property useLivingStreets how willing the walk is to take living streets, 0 to 1. Above 0.5
 *   favours them (1 multiplies their cost by 0.8); Valhalla's default for walking is 0.6.
 */
@Serializable
data class PedestrianCosting(
    @SerialName("walkway_factor") val walkwayFactor: Double = WALKWAY_FACTOR,
    @SerialName("use_living_streets") val useLivingStreets: Double = USE_LIVING_STREETS,
) {
    companion object {
        /**
         * On 15 walks of 1 to 3 km in a dense city, 0.8 left about half of them as they were and
         * 0.6 made two of them a tenth longer; with 0.7 none grew by more than 6 %, and the share
         * of the walks inside parks went from 3 to 8 %.
         */
        const val WALKWAY_FACTOR = 0.7

        /**
         * With footways at 0.6 and living streets at Valhalla's default, one walk went a quarter
         * longer through a pedestrian zone; at 1 it took the living street on its way instead.
         */
        const val USE_LIVING_STREETS = 1.0
    }
}

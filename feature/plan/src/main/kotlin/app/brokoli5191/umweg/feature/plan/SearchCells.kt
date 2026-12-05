package app.brokoli5191.umweg.feature.plan

import app.brokoli5191.umweg.core.wander.geo.BoundingBox
import kotlin.math.floor

/**
 * How many cells of the places cache a search area touches. The grid is the one of `Cells` in
 * core/data (cache/Cells.kt, internal there): 0.01° cells, counted from the south pole and the
 * antimeridian. Each cell costs requests to the public servers, so a search above [MAX] is
 * not made.
 */
internal object SearchCells {
    private const val SIZE_DEGREES = 0.01

    /** About eleven 6 x 6 blocks per source: a long city walk, not a hike. */
    const val MAX = 400L

    fun count(box: BoundingBox): Long {
        val rows = row(box.north) - row(box.south) + 1
        val columns = column(box.east) - column(box.west) + 1
        return rows * columns
    }

    private fun row(lat: Double): Long = floor((lat + 90.0) / SIZE_DEGREES).toLong()

    private fun column(lon: Double): Long = floor((lon + 180.0) / SIZE_DEGREES).toLong()
}

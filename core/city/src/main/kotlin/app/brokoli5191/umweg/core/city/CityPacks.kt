package app.brokoli5191.umweg.core.city

import app.brokoli5191.umweg.core.wander.geo.BoundingBox
import app.brokoli5191.umweg.core.wander.geo.LatLon
import kotlinx.serialization.json.Json

/** The installed city packs. */
class CityPacks(val all: List<CityPack>) {
    /**
     * The packs that apply: those whose area contains [position] or touches [box] (the route's
     * or the corridor's). A walk across a city border uses both packs.
     */
    fun active(position: LatLon? = null, box: BoundingBox? = null): List<CityPack> = all.filter { pack ->
        (position != null && position in pack.area) || (box != null && pack.area.intersects(box))
    }

    companion object {
        /** Lenient about unknown keys; the schema test in CI is strict. */
        val json = Json { ignoreUnknownKeys = true }

        fun parsePack(text: String): CityPack = json.decodeFromString(CityPack.serializer(), text)

        fun parseCurated(text: String): CuratedFile = json.decodeFromString(CuratedFile.serializer(), text)
    }
}

package app.brokoli5191.umweg.core.data.poi

import app.brokoli5191.umweg.core.city.CuratedPlace
import app.brokoli5191.umweg.core.wander.geo.BoundingBox
import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.poi.Attribution
import app.brokoli5191.umweg.core.wander.poi.Image
import app.brokoli5191.umweg.core.wander.poi.Poi
import app.brokoli5191.umweg.core.wander.poi.SourceKind
import app.brokoli5191.umweg.core.wander.poi.Text

/**
 * Hand-picked places from the app's assets: the global list or one city's. They ship with the
 * app, so nothing is fetched or cached.
 *
 * @param id `curated` for the global list, `<city>/curated` for a pack's.
 */
class CuratedPlaces(val id: String, private val places: List<CuratedPlace>) {
    fun inside(box: BoundingBox, languages: List<String>): List<Poi> =
        places.filter { LatLon(it.lat, it.lon) in box }.map { it.toPoi(languages) }

    private fun CuratedPlace.toPoi(languages: List<String>): Poi = Poi(
        id = "${this@CuratedPlaces.id}:$id",
        category = category,
        position = LatLon(lat, lon),
        attribution = Attribution(source = SourceKind.Curated),
        name = pick(names, languages)?.second,
        wikidata = wikidata,
        text = pick(texts, languages)?.let { (lang, value) -> Text(value, lang) },
        image = image?.let { Image(url = it.url, license = it.license, credit = it.credit, page = it.page) },
        curated = true,
    )
}

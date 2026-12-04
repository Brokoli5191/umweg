package app.brokoli5191.umweg.core.city

import app.brokoli5191.umweg.core.wander.poi.Category
import kotlinx.serialization.Serializable

/**
 * Hand-picked places: `assets/curated/global.json` and each pack's `curated.json`
 * (`docs/curated.schema.json`).
 */
@Serializable
data class CuratedFile(val places: List<CuratedPlace> = emptyList())

/**
 * @property example a sample entry that shows the format; the app shows it like any other.
 * @property names the place's name per language.
 * @property texts a few sentences per language.
 */
@Serializable
data class CuratedPlace(
    val id: String,
    val names: Map<String, String>,
    val lat: Double,
    val lon: Double,
    val category: Category,
    val texts: Map<String, String> = emptyMap(),
    val image: CuratedImage? = null,
    val wikidata: String? = null,
    val example: Boolean = false,
)

@Serializable
data class CuratedImage(val url: String, val license: String, val credit: String? = null, val page: String? = null)

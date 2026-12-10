package app.brokoli5191.umweg.core.wander.poi

import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.geo.Polyline
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** What a place is. It picks the glyph, the label and the weight. */
@Serializable
enum class Category {
    @SerialName("art") Art,
    @SerialName("tree") Tree,
    @SerialName("historic") Historic,
    @SerialName("curiosity") Curiosity,
    @SerialName("fountain") Fountain,
    @SerialName("park") Park,
    @SerialName("notable") Notable,
}

/**
 * A place worth walking past.
 *
 * @property id stable across fetches: the source's id, a colon, the place's id in the source.
 * @property name in the best language the source has; null when the place has none (the
 *   app then shows the category instead).
 * @property wikidata the Wikidata item (`Q…`) when the source knows it; the strongest hint
 *   that two sources mean the same place.
 * @property article a Wikipedia article about the place, read for the extract.
 * @property text a description with the language it is written in.
 * @property curated hand-picked for Umweg rather than taken from a data set.
 * @property enrichOnly the record may not be about a place at all (a Wikipedia article whose
 *   coordinate says nothing about what it marks: often an event or an organization). It only
 *   adds its article, picture and text to a place another source has, and is dropped
 *   otherwise (see [dedupe]).
 * @property group what the source says puts places together, a key the source makes up
 *   (`stolperstein|<street>|<number>` for the stumbling stones of one address); null for a
 *   place that is never bundled. See [bundle].
 * @property members the places a bundle stands for, in the order [bundle] sorts them; empty
 *   for a place that is just itself.
 * @property park the ground of a park, whatever category the place has (a park in a list of
 *   monuments is historic); null for a place that is no park, or a park mapped as a point.
 */
@Serializable
data class Poi(
    val id: String,
    val category: Category,
    val position: LatLon,
    val attribution: Attribution,
    val name: String? = null,
    val wikidata: String? = null,
    val article: Article? = null,
    val text: Text? = null,
    val image: Image? = null,
    val year: Int? = null,
    val curated: Boolean = false,
    val enrichOnly: Boolean = false,
    val group: String? = null,
    val members: List<Member> = emptyList(),
    val park: ParkArea? = null,
) {
    /** Several places shown as one (see [bundle]). */
    val isBundle: Boolean get() = members.size >= 2
}

/**
 * The ground of a park: where a walk goes into it (see `Parks`) and when it is open.
 *
 * @property outlines the park's edges, each an encoded polyline with 6 digits ([Polyline]) whose
 *   last point is its first: the outer edge, or several for a park in parts, and the edges of
 *   the holes in it. A point is in the park if it lies inside an odd number of them.
 * @property openingHours the park's `opening_hours` in OpenStreetMap's syntax (see
 *   [OpeningHours]); null for a park that has none.
 */
@Serializable
data class ParkArea(val outlines: List<String>, val openingHours: String? = null) {
    /** [outlines] decoded. */
    val rings: List<List<LatLon>> by lazy { outlines.map { Polyline.decode(it) } }
}

/**
 * One of the places a bundle stands for: its id (see [Poi.id]), the name it had, if any, and
 * where it lies (null only in a made-up bundle, as in a preview or a test, which then counts by its own
 * position; [bundle] always fills it).
 */
@Serializable
data class Member(val id: String, val name: String? = null, val position: LatLon? = null)

/**
 * Text in a known language (an ISO 639 code), or in an unknown one when [language] is null.
 * [credit] names its source when that is not the place's own (a Wikipedia extract for an
 * OpenStreetMap place). [inscription] marks the words written on a memorial, as against a
 * description of it: in a merge a description is the better text.
 */
@Serializable
data class Text(
    val value: String,
    val language: String? = null,
    val credit: Attribution? = null,
    val inscription: Boolean = false,
)

/** A Wikipedia article: the wiki's language code and the page title. */
@Serializable
data class Article(val language: String, val title: String)

/**
 * A picture of a place.
 *
 * @property file the file name on Wikimedia Commons (or the article's wiki), when the license
 *   and author are to be looked up there.
 * @property page where the license and the author are stated.
 */
@Serializable
data class Image(
    val url: String,
    val file: String? = null,
    val license: String? = null,
    val credit: String? = null,
    val page: String? = null,
)

/**
 * Where a place's data comes from, for the source line under it.
 *
 * @property name the data set's name (city data) in the best language the pack has.
 * @property link the place's page at the source, or the data set's page.
 * @property notice wording the license asks for, verbatim.
 */
@Serializable
data class Attribution(
    val source: SourceKind,
    /** The license of the place's data (`ODbL`, `CC BY 4.0`, …); null for hand-picked places. */
    val license: String? = null,
    val name: String? = null,
    val link: String? = null,
    val notice: String? = null,
)

@Serializable
enum class SourceKind { OpenStreetMap, Wikipedia, CityData, Curated }

/**
 * A single street or park tree. Trees are not stops: they feed the search for tree-lined
 * stretches (docs/SPEC.md, section 4).
 */
@Serializable
data class TreePoint(val id: String, val position: LatLon, val species: String? = null)

/**
 * What a source found in an area. [truncated] means the source stopped at its limit and the
 * area holds more; the cache then asks again for smaller parts.
 */
@Serializable
data class PoiBatch(
    val places: List<Poi> = emptyList(),
    val trees: List<TreePoint> = emptyList(),
    val truncated: Boolean = false,
) {
    operator fun plus(other: PoiBatch) = PoiBatch(places + other.places, trees + other.trees, truncated || other.truncated)

    companion object {
        val Empty = PoiBatch()
    }
}

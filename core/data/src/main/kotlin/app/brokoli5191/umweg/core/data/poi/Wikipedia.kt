package app.brokoli5191.umweg.core.data.poi

import app.brokoli5191.umweg.core.data.net.SourceUnavailableException
import app.brokoli5191.umweg.core.data.net.fetch
import app.brokoli5191.umweg.core.wander.geo.BoundingBox
import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.geo.distanceTo
import app.brokoli5191.umweg.core.wander.poi.Article
import app.brokoli5191.umweg.core.wander.poi.Attribution
import app.brokoli5191.umweg.core.wander.poi.Category
import app.brokoli5191.umweg.core.wander.poi.Image
import app.brokoli5191.umweg.core.wander.poi.Poi
import app.brokoli5191.umweg.core.wander.poi.PoiBatch
import app.brokoli5191.umweg.core.wander.poi.SourceKind
import app.brokoli5191.umweg.core.wander.poi.Text
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.SerialName
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonTransformingSerializer
import okhttp3.Call
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import java.io.IOException
import java.text.Normalizer
import java.util.Locale
import kotlin.math.cos
import kotlin.math.min

/**
 * Notable places from Wikipedia's GeoSearch (docs/DATA_SOURCES.md). The wikis of `languages`
 * are asked at once, at most [MAX_CONCURRENT] requests of this source at a time whatever the
 * boxes, and their answers are read in the order of `languages`: an article whose Wikidata item
 * an earlier wiki already returned is skipped, so each place comes in the best language there is.
 *
 * Not every geotagged article is about a place. Articles whose coordinate marks an area or an
 * event (a city, a river, a siege) are left out, and so are articles placed exactly on such a
 * coordinate (a club "in" a city gets the city's coordinate). An article whose coordinate says
 * nothing about what it marks in every wiki is [Poi.enrichOnly].
 *
 * @param apiUrl the action API of a wiki, with `%s` for the language code.
 */
class WikipediaPoiSource(
    private val client: Call.Factory,
    private val apiUrl: String = DEFAULT_API,
    private val limit: Int = MAX_LIMIT,
) : PoiSource {
    override val id = "wikipedia"

    /** Every request of this source, for any box and wiki, waits for one of these. */
    private val gate = Semaphore(MAX_CONCURRENT)

    override suspend fun fetch(box: BoundingBox, languages: List<String>): PoiBatch {
        val found = LinkedHashMap<String, Poi>()
        val left = mutableSetOf<String>()
        var truncated = false
        val answers = coroutineScope {
            languages.distinct().map { language ->
                async {
                    val body = gate.withPermit { client.fetch(Request.Builder().url(searchUrl(language, clamp(box))).build()) }.successBody(SOURCE)
                    language to readQuery(body, "$SOURCE ($language)")
                }
            }.awaitAll()
        }
        for ((language, response) in answers) {
            val pages = response.query?.pages.orEmpty().sortedBy { it.index }
            truncated = truncated || pages.size >= limit || response.`continue` != null
            val areas = pages.mapNotNull { it.coordinate()?.takeIf(Coordinate::isArea) }
            for (page in pages) {
                val coordinate = page.coordinate() ?: continue
                val key = page.pageprops?.wikibaseItem ?: "$language:${page.pageid ?: page.title}"
                if (key in left) continue
                if (coordinate.isArea() || areas.any { it.sameSpot(coordinate) }) {
                    // Left out in every language, even where another wiki types it as a place.
                    if (key !in found) left += key
                    continue
                }
                val vague = coordinate.type == null
                val earlier = found[key]
                if (earlier == null) {
                    found[key] = page.toPoi(language, coordinate)?.copy(enrichOnly = vague) ?: continue
                } else if (earlier.enrichOnly && !vague) {
                    // Another wiki says what the coordinate marks.
                    found[key] = earlier.copy(enrichOnly = false)
                }
            }
        }
        return PoiBatch(places = found.values.toList(), truncated = truncated)
    }

    private fun searchUrl(language: String, box: BoundingBox): HttpUrl = api(apiUrl, language).newBuilder()
        .addQueryParameter("action", "query")
        .addQueryParameter("format", "json")
        .addQueryParameter("formatversion", "2")
        .addQueryParameter("generator", "geosearch")
        // GeoSearch wants top|left|bottom|right.
        .addQueryParameter("ggsbbox", listOf(box.north, box.west, box.south, box.east).joinToString("|") { f(it) })
        .addQueryParameter("ggslimit", limit.toString())
        .addQueryParameter("ggsnamespace", "0")
        // Page images through page props: `prop=pageimages` answers for at most 50 pages.
        .addQueryParameter("prop", "coordinates|pageprops")
        .addQueryParameter("coprop", "type|dim")
        .addQueryParameter("colimit", "max")
        .addQueryParameter("ppprop", "wikibase_item|page_image_free")
        .build()

    companion object {
        const val DEFAULT_API = "https://%s.wikipedia.org/w/api.php"

        /** The most GeoSearch returns at once without a bot flag. */
        const val MAX_LIMIT = 500

        /**
         * Requests of this source at once. Wikimedia allows three concurrent requests per client
         * (docs/DATA_SOURCES.md); one is left for the detail sheet.
         */
        const val MAX_CONCURRENT = 2

        /**
         * GeoSearch answers "toobig" for large boxes; walks never need more than this around
         * their middle.
         */
        const val MAX_SPAN_METERS = 10_000.0

        /**
         * Coordinate types ({{coord}}'s `type:`) of areas and events. Anything else with a type
         * (landmark, building, railwaystation, edu, camera, …) is taken as a place.
         */
        val AREA_TYPES = setOf(
            "country", "satellite", "state", "adm1st", "adm2nd", "adm3rd", "city", "isle",
            "waterbody", "river", "glacier", "forest", "mountain", "pass", "airport", "event",
        )

        /** A coordinate whose object is larger than this (`dim`, in meters) marks an area. */
        const val MAX_DIM_METERS = 2_000
    }
}

/**
 * Reads what the detail sheet shows of a Wikipedia article: the opening sentences and the
 * license and author of its picture. The article is the one in the first of the languages that
 * has one; for a place in another language than the app's, Wikidata names it.
 */
class WikipediaDetails(
    private val client: Call.Factory,
    private val apiUrl: String = WikipediaPoiSource.DEFAULT_API,
    private val wikidataUrl: String = WIKIDATA_API,
    private val commonsUrl: String = COMMONS_API,
) {
    /**
     * [poi] with its text and image filled in where the article or the image file has them;
     * not [Details.final] if Wikidata could not say which article is in the wanted language.
     */
    suspend fun complete(poi: Poi, languages: List<String>): Details {
        val (article, final) = article(poi, languages)
        val file = poi.image?.file?.takeIf { poi.image?.license == null }
        if (article == null && file == null) return Details(poi, final)
        // Files of the shared repository resolve through every wiki; without an article, ask Commons.
        val base = if (article != null) api(apiUrl, article.language) else commonsUrl.toHttpUrl()
        // OSM tags may hold decomposed Unicode; MediaWiki's titles are NFC.
        val title = article?.title?.let { Normalizer.normalize(it, Normalizer.Form.NFC) }
        val titles = listOfNotNull(title, file?.let { "File:$it" })
        val url = base.newBuilder()
            .addQueryParameter("action", "query")
            .addQueryParameter("format", "json")
            .addQueryParameter("formatversion", "2")
            .addQueryParameter("prop", "extracts|imageinfo|info")
            // A title may name a redirect, whose own page has no extract.
            .addQueryParameter("redirects", "1")
            .addQueryParameter("exintro", "1")
            .addQueryParameter("explaintext", "1")
            .addQueryParameter("exsentences", "4")
            .addQueryParameter("inprop", "url")
            .addQueryParameter("iiprop", "url|extmetadata")
            .addQueryParameter("iiurlwidth", "960")
            .addQueryParameter("iiextmetadatafilter", "LicenseShortName|Artist")
            .addQueryParameter("titles", titles.joinToString("|"))
            .build()
        val body = client.fetch(Request.Builder().url(url).build()).successBody(SOURCE)
        val what = if (article != null) "$SOURCE details" else "Commons details"
        // A titles query always answers with `query.pages`, even for missing pages: an answer without is no answer (a portal's `{}`).
        val query = readQuery(body, what).query ?: throw SourceUnavailableException("$what answered without a query")
        val pages = query.pages
        val wanted = title?.let(query::resolve)
        val articlePage = pages.firstOrNull { it.ns == 0 && it.missing != true && it.title == wanted }
            // Only the article was asked for in namespace 0: whatever title games the answer plays, it is that page.
            ?: if (title != null) pages.singleOrNull { page -> page.ns == 0 && page.missing != true } else null
        val filePage = pages.firstOrNull { it.ns == 6 }?.imageinfo?.firstOrNull()
        val ownArticle = poi.attribution.source == SourceKind.Wikipedia
        val text = articlePage?.extract?.trim()?.takeIf { it.isNotEmpty() }?.let { extract ->
            // An extract for a place from elsewhere names Wikipedia on its own line.
            val credit = if (ownArticle) null else Attribution(SourceKind.Wikipedia, WIKIPEDIA_LICENSE, link = articlePage.fullurl)
            Text(extract, article?.language, credit)
        }
        val image = poi.image?.let { image ->
            if (filePage == null) {
                image
            } else {
                image.copy(
                    url = filePage.thumburl ?: image.url,
                    page = filePage.descriptionurl ?: image.page,
                    license = filePage.extmetadata?.licenseShortName?.value?.let(::plain)?.takeIf { it.isNotEmpty() },
                    credit = filePage.extmetadata?.artist?.value?.let(::plain)?.takeIf { it.isNotEmpty() },
                )
            }
        }
        val completed = poi.copy(
            article = if (articlePage != null) article else poi.article,
            text = text ?: poi.text,
            image = image,
            attribution = if (ownArticle && articlePage?.fullurl != null) {
                poi.attribution.copy(link = articlePage.fullurl)
            } else {
                poi.attribution
            },
        )
        return Details(completed, final)
    }

    /**
     * The place's own article if it is in the first of [languages]; otherwise the first article
     * Wikidata links the place's item to, in the order of [languages]; the place's own article
     * if there is none. When Wikidata cannot be asked, the place's own article too, but then the
     * answer is not final.
     */
    private suspend fun article(poi: Poi, languages: List<String>): Pair<Article?, Boolean> {
        val own = poi.article
        val item = poi.wikidata ?: return own to true
        if (own != null && own.language == languages.firstOrNull()) return own to true
        val sites = languages.distinct().associateBy { "${it.replace('-', '_')}wiki" }
        val url = wikidataUrl.toHttpUrl().newBuilder()
            .addQueryParameter("action", "wbgetentities")
            .addQueryParameter("format", "json")
            .addQueryParameter("formatversion", "2")
            .addQueryParameter("ids", item)
            .addQueryParameter("props", "sitelinks")
            .addQueryParameter("sitefilter", sites.keys.joinToString("|"))
            .build()
        val links = try {
            val body = client.fetch(Request.Builder().url(url).build()).successBody(SOURCE)
            val response = json.decodeFromString(EntitiesResponse.serializer(), body)
            response.error?.let { throw SourceUnavailableException("Wikidata: ${it.code} ${it.info}") }
            // wbgetentities echoes every id asked for (a missing one as `{"missing":""}`): none is no answer (a portal's `{}`).
            if (response.entities.isEmpty()) throw SourceUnavailableException("Wikidata answered without entities")
            response.entities[item]?.sitelinks.orEmpty()
        } catch (e: IOException) {
            return own to false
        } catch (e: SerializationException) {
            return own to false
        }
        return (sites.entries.firstNotNullOfOrNull { (site, language) -> links[site]?.title?.let { Article(language, it) } } ?: own) to true
    }

    private companion object {
        const val COMMONS_API = "https://commons.wikimedia.org/w/api.php"
        const val WIKIDATA_API = "https://www.wikidata.org/w/api.php"
    }
}

private const val SOURCE = "Wikipedia"

/** Wikipedia's text license since June 2023. */
internal const val WIKIPEDIA_LICENSE = "CC BY-SA 4.0"

private val json = Json { ignoreUnknownKeys = true }

/**
 * What a MediaWiki API answered to a query. The API reports a failure as an `error` object
 * with HTTP 200; an answer that is no JSON is no answer either.
 *
 * @throws SourceUnavailableException for both, so nothing is cached for them.
 */
private fun readQuery(body: String, what: String): QueryResponse {
    val response = try {
        json.decodeFromString(QueryResponse.serializer(), body)
    } catch (e: IllegalArgumentException) { // SerializationException is one
        throw SourceUnavailableException("$what answered something unreadable", e)
    }
    response.error?.let { throw SourceUnavailableException("$what: ${it.code} ${it.info}") }
    return response
}

private fun api(pattern: String, language: String): HttpUrl = pattern.format(language).toHttpUrl()

private fun f(value: Double) = String.format(Locale.ROOT, "%.6f", value)

/** At most [WikipediaPoiSource.MAX_SPAN_METERS] each way, around the box's middle. */
internal fun clamp(box: BoundingBox): BoundingBox {
    val midLat = (box.south + box.north) / 2
    val midLon = (box.west + box.east) / 2
    val halfLat = min((box.north - box.south) / 2, WikipediaPoiSource.MAX_SPAN_METERS / 2 / METERS_PER_DEGREE)
    val halfLon = min((box.east - box.west) / 2, WikipediaPoiSource.MAX_SPAN_METERS / 2 / (METERS_PER_DEGREE * cos(Math.toRadians(midLat))))
    return BoundingBox(midLat - halfLat, midLon - halfLon, midLat + halfLat, midLon + halfLon)
}

private const val METERS_PER_DEGREE = 111_195.0

/** Wikimedia's metadata is HTML; the sheet shows text. */
internal fun plain(html: String): String =
    html.replace(Regex("<[^>]*>"), "")
        .replace("&amp;", "&").replace("&quot;", "\"").replace("&#039;", "'").replace("&#39;", "'")
        .replace("&lt;", "<").replace("&gt;", ">").replace("&nbsp;", " ")
        .replace(Regex("\\s+"), " ").trim()

private fun Page.coordinate(): Coordinate? = coordinates?.firstOrNull { it.primary != false }

private fun Coordinate.isArea(): Boolean = type in WikipediaPoiSource.AREA_TYPES || (dim ?: 0) > WikipediaPoiSource.MAX_DIM_METERS

/** Within a couple of meters: one coordinate copied to another article. */
private fun Coordinate.sameSpot(other: Coordinate): Boolean =
    LatLon(lat, lon).distanceTo(LatLon(other.lat, other.lon)) <= 2.0

/** "Name (Town)" → "Name": the parentheses only tell articles apart. */
internal fun placeName(title: String): String = title.replace(Regex("\\s*\\([^()]*\\)$"), "").ifBlank { title }

/** The article's address: spaces as underscores, everything else that does not belong in a path segment encoded. */
internal fun articleLink(language: String, title: String): String =
    "https://$language.wikipedia.org/wiki/".toHttpUrl().newBuilder().addPathSegment(title.replace(' ', '_')).build().toString()

private fun Page.toPoi(language: String, coordinate: Coordinate): Poi? {
    val title = title ?: return null
    val base = "https://$language.wikipedia.org/wiki/"
    return Poi(
        id = "wikipedia:$language:${pageid ?: title}",
        category = Category.Notable,
        position = LatLon(coordinate.lat, coordinate.lon),
        attribution = Attribution(
            source = SourceKind.Wikipedia,
            license = WIKIPEDIA_LICENSE,
            link = articleLink(language, title),
        ),
        name = placeName(title),
        wikidata = pageprops?.wikibaseItem,
        article = Article(language, title),
        // Drawings (logos, maps, flags) come as SVG; a place's picture is a photo.
        image = pageprops?.pageImageFree?.takeUnless { it.isBlank() || it.endsWith(".svg", ignoreCase = true) }?.let { file ->
            val url = "${base}Special:FilePath/".toHttpUrl().newBuilder()
                .addPathSegment(file).addQueryParameter("width", "960").build().toString()
            Image(url = url, file = file)
        },
    )
}

@Serializable
private class QueryResponse(
    val query: Query? = null,
    val error: ApiError? = null,
    val `continue`: kotlinx.serialization.json.JsonObject? = null,
)

@Serializable
private class ApiError(val code: String = "", val info: String = "")

@Serializable
private class Query(
    val pages: List<Page> = emptyList(),
    val normalized: List<TitleChange> = emptyList(),
    val redirects: List<TitleChange> = emptyList(),
) {
    /** The title of the page [title] ends up on: normalized, then through the redirects (chains are resolved). */
    fun resolve(title: String): String {
        var at = title
        repeat(normalized.size) { at = normalized.firstOrNull { it.from == at }?.to ?: return@repeat }
        repeat(redirects.size) { at = redirects.firstOrNull { it.from == at }?.to ?: return at }
        return at
    }
}

@Serializable
private class TitleChange(val from: String = "", val to: String = "")

@Serializable
private class Page(
    val pageid: Long? = null,
    val ns: Int = 0,
    val title: String? = null,
    val index: Int = 0,
    val missing: Boolean? = null,
    val coordinates: List<Coordinate>? = null,
    val pageprops: PageProps? = null,
    val extract: String? = null,
    val fullurl: String? = null,
    val imageinfo: List<ImageInfo>? = null,
)

@Serializable
private class Coordinate(
    val lat: Double,
    val lon: Double,
    val primary: Boolean? = null,
    val type: String? = null,
    val dim: Int? = null,
)

@Serializable
private class PageProps(
    @SerialName("wikibase_item") val wikibaseItem: String? = null,
    @SerialName("page_image_free") val pageImageFree: String? = null,
)

@Serializable
private class ImageInfo(
    val thumburl: String? = null,
    val descriptionurl: String? = null,
    val extmetadata: ExtMetadata? = null,
)

@Serializable
private class ExtMetadata(
    @SerialName("LicenseShortName") val licenseShortName: MetadataValue? = null,
    @SerialName("Artist") val artist: MetadataValue? = null,
)

@Serializable
private class MetadataValue(val value: String? = null)

@Serializable
private class EntitiesResponse(val entities: Map<String, Entity> = emptyMap(), val error: ApiError? = null)

@Serializable
private class Entity(@Serializable(with = SitelinksSerializer::class) val sitelinks: Map<String, Sitelink> = emptyMap())

/** MediaWiki is PHP: an empty map may come as `[]`. */
private object SitelinksSerializer : JsonTransformingSerializer<Map<String, Sitelink>>(
    MapSerializer(String.serializer(), Sitelink.serializer()),
) {
    override fun transformDeserialize(element: JsonElement): JsonElement =
        if (element is JsonArray && element.isEmpty()) JsonObject(emptyMap()) else element
}

@Serializable
private class Sitelink(val title: String? = null)

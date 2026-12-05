package app.brokoli5191.umweg.core.data.city

import app.brokoli5191.umweg.core.city.AdapterType
import app.brokoli5191.umweg.core.city.CityPack
import app.brokoli5191.umweg.core.city.SourceSpec
import app.brokoli5191.umweg.core.city.TextField
import app.brokoli5191.umweg.core.data.net.SourceUnavailableException
import app.brokoli5191.umweg.core.data.net.fetch
import app.brokoli5191.umweg.core.data.poi.Counted
import app.brokoli5191.umweg.core.data.poi.PoiSource
import app.brokoli5191.umweg.core.data.poi.pick
import app.brokoli5191.umweg.core.data.poi.yearIn
import app.brokoli5191.umweg.core.wander.geo.BoundingBox
import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.poi.Attribution
import app.brokoli5191.umweg.core.wander.poi.Category
import app.brokoli5191.umweg.core.wander.poi.Image
import app.brokoli5191.umweg.core.wander.poi.Poi
import app.brokoli5191.umweg.core.wander.poi.PoiBatch
import app.brokoli5191.umweg.core.wander.poi.SourceKind
import app.brokoli5191.umweg.core.wander.poi.Text
import app.brokoli5191.umweg.core.wander.poi.TreePoint
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import java.util.Locale
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days

/** The [PoiSource] for one declarative source of a city pack (docs/ADDING_A_CITY.md). */
fun citySource(pack: CityPack, spec: SourceSpec, client: Call.Factory): PoiSource = CitySource(pack, spec, client)

private class CitySource(private val pack: CityPack, private val spec: SourceSpec, private val client: Call.Factory) : PoiSource {
    override val id = "${pack.id}/${spec.id}"
    override val ttl: Duration = spec.ttlDays.days
    override val whole = spec.type == AdapterType.GeoJsonUrl || spec.type == AdapterType.CsvUrl

    private val mapper = RecordMapper(pack, spec, id)

    override suspend fun fetch(box: BoundingBox, languages: List<String>): PoiBatch = fetchCounted(box, languages).batch

    override suspend fun fetchCounted(box: BoundingBox, languages: List<String>): Counted {
        val body = client.fetch(Request.Builder().url(requestUrl(spec, box)).build()).successBody(spec.names.values.first())
        var matched: Int? = null
        val (records, truncated) = try {
            when (spec.type) {
                AdapterType.CsvUrl -> csvRecords(body, spec.delimiter.single()) to false
                else -> Json.parseToJsonElement(body).let { root ->
                    matched = matchedCount(root)
                    geoJsonRecords(root) to (!whole && cutOff(root, spec.limit))
                }
            }
        } catch (e: IllegalArgumentException) {
            throw SourceUnavailableException("${spec.id}: unreadable answer", e)
        }
        return Counted(mapper.map(records, languages).copy(truncated = truncated), matched.takeIf { truncated })
    }

    override fun treeCredit(languages: List<String>): Attribution = mapper.attribution(languages)
}

/** The request for [box]; static files ignore it. Extra `params` override the defaults. */
internal fun requestUrl(spec: SourceSpec, box: BoundingBox): HttpUrl {
    val base = spec.url.toHttpUrl()
    val query: Map<String, String> = when (spec.type) {
        AdapterType.WfsGeoJson -> linkedMapOf(
            "service" to "WFS",
            "version" to "1.1.0",
            "request" to "GetFeature",
            "typeName" to checkNotNull(spec.layer) { "wfs-geojson needs a layer" },
            "outputFormat" to "json",
            "srsName" to "EPSG:4326",
            // WFS 1.1.0 with EPSG:4326 (not the URN form) takes longitude first.
            "bbox" to listOf(box.west, box.south, box.east, box.north).joinToString(",") { f(it) } + ",EPSG:4326",
            "maxFeatures" to spec.limit.toString(),
        )
        AdapterType.ArcGisFeatureServer -> linkedMapOf(
            "where" to "1=1",
            "geometry" to listOf(box.west, box.south, box.east, box.north).joinToString(",") { f(it) },
            "geometryType" to "esriGeometryEnvelope",
            "inSR" to "4326",
            "spatialRel" to "esriSpatialRelIntersects",
            "outFields" to "*",
            "returnGeometry" to "true",
            "outSR" to "4326",
            "f" to "geojson",
            "resultRecordCount" to spec.limit.toString(),
        )
        AdapterType.Socrata -> linkedMapOf(
            // within_box(column, top-left latitude, top-left longitude, bottom-right latitude, bottom-right longitude)
            "\$where" to "within_box(${checkNotNull(spec.geometryField) { "socrata needs a geometryField" }}, " +
                listOf(box.north, box.west, box.south, box.east).joinToString(", ") { f(it) } + ")",
            "\$limit" to spec.limit.toString(),
        )
        AdapterType.GeoJsonUrl, AdapterType.CsvUrl -> emptyMap()
    } + spec.params
    val builder = when (spec.type) {
        AdapterType.ArcGisFeatureServer -> base.newBuilder().addPathSegment("query")
        else -> base.newBuilder()
    }
    query.forEach { (key, value) -> builder.setQueryParameter(key, value) }
    return builder.build()
}

private fun f(value: Double) = String.format(Locale.ROOT, "%.6f", value)

/** Turns records into places and trees as the pack's field mapping says. */
internal class RecordMapper(private val pack: CityPack, private val spec: SourceSpec, private val sourceId: String) {
    private val fields = spec.fields

    /** The dataset as the source line names it, in the first of [languages] it has. */
    fun attribution(languages: List<String>) = Attribution(
        source = SourceKind.CityData,
        license = spec.license,
        name = spec.name(languages),
        link = spec.link,
        notice = spec.notice,
    )

    fun map(records: List<Record>, languages: List<String>): PoiBatch {
        val attribution = attribution(languages)
        val places = mutableListOf<Poi>()
        val trees = mutableListOf<TreePoint>()
        records.forEachIndexed { index, record ->
            if (fields.skip.any { (field, values) -> record[field] in values }) return@forEachIndexed
            val position = record.position ?: coordinates(record) ?: return@forEachIndexed
            val category = category(record) ?: return@forEachIndexed
            val id = "$sourceId:" + (fields.id?.let { record[it] } ?: record.id ?: "#$index")
            if (category == Category.Tree) {
                trees += TreePoint(id, position, fields.species?.let { record[it] })
            } else {
                places += Poi(
                    id = id,
                    category = category,
                    position = position,
                    attribution = attribution,
                    name = fields.name?.let { text(record, it, languages)?.value },
                    wikidata = fields.wikidata?.let { record[it] }?.takeIf { WIKIDATA.matches(it) },
                    text = fields.description?.let { text(record, it, languages) },
                    image = fields.image?.let { record[it] }?.takeIf { it.startsWith("https://") }?.let { url ->
                        Image(
                            url = url,
                            license = fields.imageLicense?.let { record[it] } ?: spec.license,
                            credit = fields.imageCredit?.let { record[it] } ?: spec.notice,
                        )
                    },
                    year = fields.year?.let { yearIn(record[it]) },
                )
            }
        }
        return PoiBatch(places, trees)
    }

    private fun coordinates(record: Record): LatLon? {
        val lat = fields.lat?.let { record[it] }?.replace(',', '.')?.toDoubleOrNull() ?: return null
        val lon = fields.lon?.let { record[it] }?.replace(',', '.')?.toDoubleOrNull() ?: return null
        return if (lat in -90.0..90.0 && lon in -180.0..180.0) LatLon(lat, lon) else null
    }

    private fun category(record: Record): Category? {
        val rule = fields.category
        rule.value?.let { return it }
        val value = rule.field?.let { record[it] }
        return value?.let { rule.map[it] } ?: rule.default
    }

    private fun text(record: Record, field: TextField, languages: List<String>): Text? {
        field.field?.let { name ->
            return record[name]?.let { Text(it.trim(), field.language ?: pack.languages.firstOrNull()) }
        }
        val values = field.fields.mapNotNull { (lang, name) -> record[name]?.let { lang to it.trim() } }.toMap()
        return pick(values, languages)?.let { (lang, value) -> Text(value, lang) }
    }

    private companion object {
        val WIKIDATA = Regex("Q[1-9][0-9]*")
    }
}

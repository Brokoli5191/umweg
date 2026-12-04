package app.brokoli5191.umweg.core.city

import app.brokoli5191.umweg.core.wander.poi.Category
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * A city pack: `app/src/main/assets/cities/<id>/city.json`. The format is described in
 * `docs/ADDING_A_CITY.md` and checked against `docs/city.schema.json`.
 *
 * @property names the city's name per language (ISO 639 code).
 * @property languages the local languages, most used first; Wikipedia is asked in these after
 *   the app language.
 * @property area where the pack applies (GeoJSON Polygon or MultiPolygon).
 * @property circuity overrides the street-network factor of the detour corridor.
 */
@Serializable
data class CityPack(
    val id: String,
    val names: Map<String, String>,
    val languages: List<String>,
    val area: Area,
    val timezone: String,
    val sources: List<SourceSpec> = emptyList(),
    val categoryWeights: Map<Category, Double> = emptyMap(),
    val circuity: Double? = null,
    val attribution: List<PackAttribution> = emptyList(),
) {
    /** The name in the first of [languages] the pack has, else in its first local language. */
    fun name(languages: List<String>): String =
        languages.firstNotNullOfOrNull { names[it] } ?: names[this.languages.firstOrNull()] ?: names.values.first()

    /** True if a source of this pack delivers trees, so OpenStreetMap's are not needed here. */
    val hasTrees: Boolean
        get() = sources.any { it.fields.category.yieldsTrees }
}

/** One line of the pack's attribution, shown on the data and attribution screen. */
@Serializable
data class PackAttribution(val text: String, val license: String, val url: String? = null)

/** Which generic adapter reads a source. */
@Serializable
enum class AdapterType {
    /** OGC WFS with a GeoJSON output format and a bbox filter. */
    @SerialName("wfs-geojson") WfsGeoJson,

    /** ArcGIS REST `query` with an envelope, as GeoJSON. */
    @SerialName("arcgis-featureserver") ArcGisFeatureServer,

    /** Socrata SODA with `within_box`, as GeoJSON. */
    @SerialName("socrata") Socrata,

    /** A static GeoJSON file, downloaded once and kept for [SourceSpec.ttlDays]. */
    @SerialName("geojson-url") GeoJsonUrl,

    /** A static CSV file with coordinate columns, downloaded once and kept for [SourceSpec.ttlDays]. */
    @SerialName("csv-url") CsvUrl,
}

/**
 * A declarative data source of a pack.
 *
 * @property names the data set's name per language, shown in the source line.
 * @property url the service or file: the WFS endpoint, the ArcGIS layer (`…/FeatureServer/0`),
 *   the Socrata resource (`…/resource/<id>.geojson`) or the file.
 * @property license the data set's license, e.g. `CC BY 4.0`.
 * @property notice attribution wording the license asks for, shown verbatim.
 * @property link the data set's page, linked from the source line.
 * @property layer the WFS feature type (`typeName`).
 * @property geometryField the Socrata column `within_box` filters on.
 * @property params further query parameters, sent as they are.
 * @property limit the most features one request may return.
 * @property ttlDays how long fetched data is kept.
 * @property delimiter the CSV field separator.
 */
@Serializable
data class SourceSpec(
    val id: String,
    val type: AdapterType,
    val names: Map<String, String>,
    val url: String,
    val license: String,
    val fields: FieldMapping,
    val notice: String? = null,
    val link: String? = null,
    val layer: String? = null,
    val geometryField: String? = null,
    val params: Map<String, String> = emptyMap(),
    val limit: Int = 5000,
    val ttlDays: Int = 7,
    val delimiter: String = ",",
) {
    fun name(languages: List<String>): String =
        languages.firstNotNullOfOrNull { names[it] } ?: names.values.first()
}

/**
 * How a source's records become places. Values name fields (properties, CSV columns).
 *
 * @property id the record's id; GeoJSON features fall back to the feature id.
 * @property lat latitude column, for records without geometry (CSV).
 * @property skip records whose field has one of the listed values are left out.
 */
@Serializable
data class FieldMapping(
    val category: CategoryRule,
    val id: String? = null,
    val name: TextField? = null,
    val lat: String? = null,
    val lon: String? = null,
    val description: TextField? = null,
    val image: String? = null,
    val imageLicense: String? = null,
    val imageCredit: String? = null,
    val year: String? = null,
    val species: String? = null,
    val wikidata: String? = null,
    val skip: Map<String, List<String>> = emptyMap(),
)

/**
 * A text field: one [field] in [language] (the pack's first local language if not given), or
 * one field per language in [fields].
 */
@Serializable
data class TextField(
    val field: String? = null,
    val fields: Map<String, String> = emptyMap(),
    val language: String? = null,
)

/**
 * The category of a record: a fixed [value], or the value of [field] looked up in [map] (with
 * [default] for values not in the map; without a default such records are left out).
 */
@Serializable
data class CategoryRule(
    val value: Category? = null,
    val field: String? = null,
    val map: Map<String, Category> = emptyMap(),
    val default: Category? = null,
) {
    val yieldsTrees: Boolean
        get() = value == Category.Tree || default == Category.Tree || Category.Tree in map.values
}

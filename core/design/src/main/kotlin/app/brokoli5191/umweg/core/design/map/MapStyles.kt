package app.brokoli5191.umweg.core.design.map

import android.content.res.AssetManager
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer

/** A basemap style ready for MapLibre, plus the attribution it requires. */
internal class MapStyle(val json: String, val attribution: String)

/**
 * Loads the app's own basemap styles (`assets/styles/paper.json` and `night.json`, derived
 * by tools/map-styles/derive_map_styles.py).
 */
internal object MapStyles {
    private const val PAPER = "styles/paper.json"
    private const val NIGHT = "styles/night.json"

    /** The vector source every basemap layer reads from. Our own layers use other sources. */
    const val BASEMAP_SOURCE = "openmaptiles"

    fun load(assets: AssetManager, dark: Boolean, tilesBaseUrl: String): MapStyle {
        val raw = assets.open(if (dark) NIGHT else PAPER).use { it.readBytes().decodeToString() }
        return parse(raw, tilesBaseUrl)
    }

    /**
     * Reads the attribution from the style metadata and points the tile URLs at
     * [tilesBaseUrl] (the style records the origin it was derived with).
     */
    fun parse(raw: String, tilesBaseUrl: String): MapStyle {
        val metadata = Json.parseToJsonElement(raw).jsonObject["metadata"]?.jsonObject
        val attribution = metadata?.get("umweg:attribution")?.jsonPrimitive?.content.orEmpty()
        val origin = metadata?.get("umweg:tilesBaseUrl")?.jsonPrimitive?.content
        val target = tilesBaseUrl.trimEnd('/')
        val json = if (origin == null || origin == target) raw else raw.replace(origin, target)
        return MapStyle(json, attribution)
    }
}

/** Labels in [language] where the data has it, otherwise the local name (`name:<lang>` → `name`). */
internal fun Style.applyLabelLanguage(language: String) {
    val field = Expression.coalesce(Expression.get("name:$language"), Expression.get("name"))
    layers.filterIsInstance<SymbolLayer>()
        .filter { it.sourceId == MapStyles.BASEMAP_SOURCE }
        .forEach { it.setProperties(PropertyFactory.textField(field)) }
}

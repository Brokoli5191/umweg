package app.brokoli5191.umweg.core.data.places

import android.content.res.AssetManager
import android.util.Log
import app.brokoli5191.umweg.core.city.CityPack
import app.brokoli5191.umweg.core.city.CityPacks
import app.brokoli5191.umweg.core.data.poi.CuratedPlaces
import java.io.FileNotFoundException
import kotlinx.serialization.SerializationException

/**
 * The city packs and hand-picked lists the app ships: `cities/<id>/city.json` with its
 * `curated.json`, and `curated/global.json` (docs/ADDING_A_CITY.md).
 *
 * @property curated each pack's hand-picked places, by pack id.
 */
class CityAssets(val packs: CityPacks, val curated: Map<String, CuratedPlaces>, val global: CuratedPlaces) {
    companion object {
        /** Reads the assets; call it off the main thread. */
        fun load(assets: AssetManager): CityAssets = read(
            // A phone lists the pack folders; Robolectric lists the files in them ("<pack>/city.json").
            list = { path -> assets.list(path).orEmpty().map { it.substringBefore('/') }.distinct() },
            open = { path ->
                try {
                    assets.open(path).use { it.reader().readText() }
                } catch (e: FileNotFoundException) {
                    null
                }
            },
        )

        /**
         * [list] names the entries of an asset folder, [open] returns a file's text or null if
         * there is none. A pack that does not parse is left out; CI's schema test keeps that from
         * shipping.
         */
        internal fun read(list: (String) -> List<String>, open: (String) -> String?): CityAssets {
            val packs = mutableListOf<CityPack>()
            val curated = mutableMapOf<String, CuratedPlaces>()
            for (folder in list("cities").sorted()) {
                val text = open("cities/$folder/city.json") ?: continue
                val pack = try {
                    CityPacks.parsePack(text)
                } catch (e: SerializationException) {
                    warn("city pack $folder", e)
                    continue
                } catch (e: IllegalArgumentException) {
                    warn("city pack $folder", e)
                    continue
                }
                packs += pack
                open("cities/$folder/curated.json")?.let { curatedText ->
                    curated[pack.id] = CuratedPlaces("${pack.id}/curated", CityPacks.parseCurated(curatedText).places)
                }
            }
            val global = open("curated/global.json")?.let { CityPacks.parseCurated(it).places }.orEmpty()
            return CityAssets(CityPacks(packs), curated, CuratedPlaces("curated", global))
        }

        private fun warn(what: String, e: Exception) {
            // Log is a stub in JVM tests.
            runCatching { Log.w("CityAssets", "Skipping $what", e) }
        }
    }
}

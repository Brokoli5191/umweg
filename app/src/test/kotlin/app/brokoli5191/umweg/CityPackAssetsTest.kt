package app.brokoli5191.umweg

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.umweg.core.data.places.CityAssets
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The city packs in the assets, read through the AssetManager the way the app reads them. A
 * pack that is in the folder but not in the app would make a city plan without its data.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class CityPackAssetsTest {
    @Test
    fun everyPackInTheAssetsLoads() {
        val cities = repoRoot.resolve("app/src/main/assets/cities")
        val folders = cities.listFiles { file -> file.resolve("city.json").isFile }.orEmpty().map { it.name }.sorted()
        val loaded = CityAssets.load(ApplicationProvider.getApplicationContext<Application>().assets)
        assertEquals(folders, loaded.packs.all.map { it.id }.sorted())
        val curated = folders.filter { cities.resolve("$it/curated.json").isFile }
        assertEquals(curated, loaded.curated.keys.sorted())
    }
}

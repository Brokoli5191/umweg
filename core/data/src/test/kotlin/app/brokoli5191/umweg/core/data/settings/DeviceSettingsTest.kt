package app.brokoli5191.umweg.core.data.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey
import app.brokoli5191.umweg.core.wander.poi.Category
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DeviceSettingsTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val file: File get() = File(folder.root, "settings.preferences_pb")

    @Test
    fun aNewInstallFollowsTheSystemAndShowsEverything() = runTest {
        val settings = DeviceSettings.create(backgroundScope) { file }
        assertEquals(UserSettings(appearance = Appearance.System, hiddenCategories = emptySet()), settings.settings.first())
    }

    @Test
    fun hiddenCategoriesCanBeShownAgain() = runTest {
        val settings = DeviceSettings.create(backgroundScope) { file }
        settings.setCategoryShown(Category.Art, shown = false)
        settings.setCategoryShown(Category.Tree, shown = false)
        assertEquals(setOf(Category.Art, Category.Tree), settings.settings.first().hiddenCategories)

        settings.setCategoryShown(Category.Art, shown = true)
        // Showing what is shown changes nothing.
        settings.setCategoryShown(Category.Park, shown = true)
        assertEquals(setOf(Category.Tree), settings.settings.first().hiddenCategories)
    }

    @Test
    fun theChoicesAreThereAfterARestart() = runTest {
        val before = CoroutineScope(coroutineContext + Job())
        DeviceSettings.create(before) { file }.apply {
            setAppearance(Appearance.Dark)
            setCategoryShown(Category.Fountain, shown = false)
        }
        // One store per file at a time: the first one goes, as with the process.
        before.coroutineContext[Job]!!.cancelAndJoin()

        val after = DeviceSettings.create(backgroundScope) { file }
        assertEquals(UserSettings(Appearance.Dark, setOf(Category.Fountain)), after.settings.first())
    }

    @Test
    fun aDamagedFileStartsOverWithTheDefaults() = runTest {
        file.writeText("not a preferences file")
        val settings = DeviceSettings.create(backgroundScope) { file }
        assertEquals(UserSettings(), settings.settings.first())

        settings.setAppearance(Appearance.Light)
        assertEquals(Appearance.Light, settings.settings.first().appearance)
    }

    @Test
    fun categoriesThisVersionDoesNotKnowAreIgnoredAndKept() = runTest {
        val store = PreferenceDataStoreFactory.create(scope = backgroundScope) { file }
        val hidden = stringSetPreferencesKey("hidden_categories")
        store.edit { it[hidden] = setOf("tree", "lighthouse") }
        val settings = DeviceSettings(store)
        assertEquals(setOf(Category.Tree), settings.settings.first().hiddenCategories)

        settings.setCategoryShown(Category.Tree, shown = true)
        assertEquals(setOf("lighthouse"), store.data.first()[hidden])
        assertEquals(emptySet<Category>(), settings.settings.first().hiddenCategories)
    }
}

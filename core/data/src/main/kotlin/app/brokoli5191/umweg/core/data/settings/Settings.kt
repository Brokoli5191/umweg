package app.brokoli5191.umweg.core.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import app.brokoli5191.umweg.core.wander.poi.Category
import java.io.File
import java.io.IOException
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * How the app looks: ink on light paper, light ink on dark paper, or white on black with the
 * map in greys (docs/SPEC.md, section 2). Earlier versions could also follow the system; such a
 * setting becomes one of these at the first start of this version ([SettingsStore.settleAppearance]).
 */
enum class Appearance { Light, Dark, Grey }

/**
 * The appearance the [stored] key stands for. A key this version does not know ("system", which
 * earlier versions stored to follow the system, one a later version wrote, or none at all on a
 * new install) stands for what the system shows now: [Appearance.Dark] when it is in night mode
 * ([systemDark]), otherwise [Appearance.Light].
 */
internal fun resolveAppearance(stored: String?, systemDark: Boolean): Appearance =
    Appearance.entries.firstOrNull { it.key == stored } ?: if (systemDark) Appearance.Dark else Appearance.Light

/**
 * What the user set in the settings. The language and the launcher icon are not here: Android
 * keeps those (the per-app language and the enabled launcher alias).
 *
 * @property appearance [Appearance.Light] only until the app has settled the appearance at its
 *   start ([SettingsStore.settleAppearance]); from then on the one stored.
 * @property hiddenCategories the kinds of places walks leave out. A category that a later
 *   version adds is shown until it is hidden.
 */
data class UserSettings(
    val appearance: Appearance = Appearance.Light,
    val hiddenCategories: Set<Category> = emptySet(),
)

/** The user's settings, as they change. */
interface SettingsStore {
    val settings: Flow<UserSettings>

    /**
     * Makes sure one of the three appearances is stored, and returns it. The app calls this once
     * at its start, before the first screen. A new install, and one that followed the system
     * before this version, take what the system shows now ([systemDark]: night mode on) and
     * keep it from then on; see [resolveAppearance].
     */
    suspend fun settleAppearance(systemDark: Boolean): Appearance

    suspend fun setAppearance(appearance: Appearance)

    suspend fun setCategoryShown(category: Category, shown: Boolean)
}

/** The settings in a preferences file on the device. Open it once per process ([open]). */
class DeviceSettings internal constructor(private val store: DataStore<Preferences>) : SettingsStore {
    /**
     * What an appearance that is missing from the file shows: the one [settleAppearance] settled
     * on, so a file that could not be written or read keeps the look of this start.
     */
    @Volatile
    private var unstored = Appearance.Light

    override val settings: Flow<UserSettings> = store.data
        // A file that cannot be read gives the defaults; the next change writes it anew.
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { it.toSettings(unstored) }
        .distinctUntilChanged()

    override suspend fun settleAppearance(systemDark: Boolean): Appearance {
        var settled = resolveAppearance(null, systemDark)
        try {
            store.edit { preferences ->
                settled = resolveAppearance(preferences[APPEARANCE], systemDark)
                // Unchanged when one was stored: then nothing is written.
                preferences[APPEARANCE] = settled.key
            }
        } catch (e: IOException) {
            // Not stored: this start shows it all the same, and the next one tries again.
        }
        unstored = settled
        return settled
    }

    override suspend fun setAppearance(appearance: Appearance) {
        store.edit { it[APPEARANCE] = appearance.key }
    }

    override suspend fun setCategoryShown(category: Category, shown: Boolean) {
        store.edit { preferences ->
            val hidden = preferences[HIDDEN_CATEGORIES].orEmpty()
            preferences[HIDDEN_CATEGORIES] = if (shown) hidden - category.key else hidden + category.key
        }
    }

    companion object {
        /** The app's settings file. */
        fun open(context: Context): DeviceSettings {
            val appContext = context.applicationContext
            return create(CoroutineScope(Dispatchers.IO + SupervisorJob())) { appContext.preferencesDataStoreFile(FILE) }
        }

        /** Settings in [file], read and written in [scope]. A damaged file starts over with the defaults. */
        internal fun create(scope: CoroutineScope, file: () -> File) = DeviceSettings(
            PreferenceDataStoreFactory.create(
                corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
                scope = scope,
                produceFile = file,
            ),
        )

        private const val FILE = "settings"

        // The stored values are lowercase keys, not enum names, so renaming a constant keeps them.
        private val APPEARANCE = stringPreferencesKey("appearance")
        private val HIDDEN_CATEGORIES = stringSetPreferencesKey("hidden_categories")

        private fun Preferences.toSettings(unstored: Appearance) = UserSettings(
            appearance = Appearance.entries.firstOrNull { it.key == this[APPEARANCE] } ?: unstored,
            // Keys of categories this version does not know are kept in the file, but ignored.
            hiddenCategories = this[HIDDEN_CATEGORIES].orEmpty().mapNotNullTo(mutableSetOf()) { key ->
                Category.entries.firstOrNull { it.key == key }
            },
        )
    }
}

private val Enum<*>.key: String get() = name.lowercase(Locale.ROOT)

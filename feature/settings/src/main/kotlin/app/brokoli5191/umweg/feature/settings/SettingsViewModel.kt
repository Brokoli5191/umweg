package app.brokoli5191.umweg.feature.settings

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.brokoli5191.umweg.core.city.CityPack
import app.brokoli5191.umweg.core.data.settings.Appearance
import app.brokoli5191.umweg.core.data.settings.SettingsStore
import app.brokoli5191.umweg.core.wander.poi.Category
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException

/**
 * The settings: appearance and categories from [store]; language and launcher icon from
 * Android, which keeps those itself; the city packs and the app's version for the cities and
 * attribution pages; the open-source licenses.
 *
 * @param languages the languages the UI is translated into (BuildConfig).
 * @param cities the city packs the app ships, read once.
 * @param licenses the open-source licenses page, read once, when it first opens.
 */
class SettingsViewModel(
    private val store: SettingsStore,
    private val locales: AppLocales,
    private val icons: LauncherIcons,
    languages: List<String>,
    cities: suspend () -> List<CityPack>,
    private val licenses: suspend () -> List<LicenseNotice>,
    version: String,
    repoUrl: String,
) : ViewModel(), SettingsActions {
    private var licensesAsked = false

    private val local = MutableStateFlow(
        SettingsUiState(
            languages = languages,
            language = locales.selected,
            icons = icons.variants,
            icon = icons.selected,
            version = version,
            repoUrl = repoUrl,
        ),
    )

    val state: StateFlow<SettingsUiState> = combine(local, store.settings) { state, settings ->
        state.copy(loaded = true, appearance = settings.appearance, hidden = settings.hiddenCategories)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), local.value)

    init {
        viewModelScope.launch {
            val packs = cities()
            local.update { it.copy(cities = packs) }
        }
    }

    /** The pages came to the front: the language may have been changed in Android's settings. */
    fun onShown() {
        local.update { it.copy(language = locales.selected, icon = icons.selected) }
    }

    /** The open-source licenses page opened: its notices are read the first time. */
    fun onLicensesShown() {
        if (licensesAsked) return
        licensesAsked = true
        viewModelScope.launch {
            val notices = licenses()
            local.update { it.copy(licenses = notices) }
        }
    }

    override fun onAppearanceChange(appearance: Appearance) {
        save("the appearance") { store.setAppearance(appearance) }
    }

    override fun onLanguageChange(tag: String?) {
        if (tag == local.value.language) return
        local.update { it.copy(language = tag) }
        locales.select(tag)
    }

    override fun onIconChange(icon: LauncherIcon) {
        if (icon == local.value.icon) return
        icons.select(icon)
        local.update { it.copy(icon = icon) }
    }

    override fun onCategoryShownChange(category: Category, shown: Boolean) {
        save("a category") { store.setCategoryShown(category, shown) }
    }

    /**
     * Writes a setting. A write that fails (the disk is full) is logged and dropped, not thrown
     * from the scope: the screen goes on showing what is stored, as it always does, since it reads
     * the store back.
     */
    private fun save(what: String, write: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                write()
            } catch (e: IOException) {
                runCatching { Log.w(TAG, "Could not save $what", e) }
            }
        }
    }

    private companion object {
        const val TAG = "Settings"
        const val STOP_TIMEOUT_MS = 5_000L
    }
}

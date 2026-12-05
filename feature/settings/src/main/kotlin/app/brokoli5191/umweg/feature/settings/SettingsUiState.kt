package app.brokoli5191.umweg.feature.settings

import app.brokoli5191.umweg.core.city.CityPack
import app.brokoli5191.umweg.core.data.settings.Appearance
import app.brokoli5191.umweg.core.wander.poi.Category

/**
 * The settings (flow D in docs/SPEC.md).
 *
 * @property loaded the stored settings have arrived; until then [appearance] and [hidden] are
 *   only defaults, and the screen leaves them out.
 * @property languages the languages the UI is translated into, as BCP 47 tags.
 * @property language the per-app language; null while the app follows the system.
 * @property icons the launcher icons this build has; the choice shows only with more than one.
 * @property hidden the categories walks leave out.
 * @property cities the city packs the app ships.
 * @property version the app's version name.
 * @property repoUrl the app's source code.
 * @property licenses the open-source licenses page; null until it has been read.
 */
data class SettingsUiState(
    val loaded: Boolean = false,
    val appearance: Appearance = Appearance.System,
    val languages: List<String> = emptyList(),
    val language: String? = null,
    val icons: List<LauncherIcon> = emptyList(),
    val icon: LauncherIcon = LauncherIcon.HandDrawn,
    val hidden: Set<Category> = emptySet(),
    val cities: List<CityPack> = emptyList(),
    val version: String = "",
    val repoUrl: String = "",
    val licenses: List<LicenseNotice>? = null,
)

/** The categories the settings switch on and off; places of the others are always walked past. */
val SwitchableCategories: List<Category> = listOf(
    Category.Art,
    Category.Tree,
    Category.Historic,
    Category.Curiosity,
    Category.Fountain,
    Category.Park,
)

/** The launcher icons (docs/SPEC.md, section 2, "App icon"). */
enum class LauncherIcon { HandDrawn, Material }

/** What the user can do on the settings pages. */
interface SettingsActions {
    fun onAppearanceChange(appearance: Appearance)

    /** [tag] null follows the system. */
    fun onLanguageChange(tag: String?)

    fun onIconChange(icon: LauncherIcon)

    fun onCategoryShownChange(category: Category, shown: Boolean)
}

/**
 * The per-app language, kept by Android (AppCompat below Android 13). Setting it recreates the
 * screens in the new language.
 */
interface AppLocales {
    /** The chosen language's tag; null while the app follows the system. */
    val selected: String?

    fun select(tag: String?)
}

/** The enabled launcher icon, kept by the package manager. */
interface LauncherIcons {
    val variants: List<LauncherIcon>

    val selected: LauncherIcon

    fun select(icon: LauncherIcon)
}

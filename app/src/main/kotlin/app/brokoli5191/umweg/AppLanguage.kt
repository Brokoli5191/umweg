package app.brokoli5191.umweg

import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import app.brokoli5191.umweg.core.design.R as DesignR
import app.brokoli5191.umweg.core.design.text.plainLanguageCode

/**
 * The language the app's UI is shown in: `ui_language` from the resources Android picks for
 * the app's locales (the per-app language, or the system's). A system language without a
 * translation therefore yields English, like the UI. A value that is no plain language code
 * (the pseudo-locales of debug builds garble it) yields English too. Search results, walking directions and
 * map labels ask for this language.
 */
class AppLanguage(context: Context) {
    private val context = context.applicationContext

    @Volatile
    private var cached: Pair<String, String>? = null

    fun current(): String {
        val chosen = AppCompatDelegate.getApplicationLocales()
        val locales = if (chosen.isEmpty) LocaleListCompat.getAdjustedDefault() else chosen
        val tags = locales.toLanguageTags()
        cached?.let { (key, language) -> if (key == tags) return language }
        val configuration = Configuration(context.resources.configuration).apply {
            setLocales(LocaleList.forLanguageTags(tags))
        }
        val language = plainLanguageCode(context.createConfigurationContext(configuration).getString(DesignR.string.ui_language))
        cached = tags to language
        return language
    }
}

/**
 * This context with the per-app language applied. From Android 13 the system applies it to the
 * whole process, so every context is localized already and this is the context itself. Before,
 * only AppCompat activities get it, so a service's strings come out in the system language
 * without this; the derived context is kept while the language stays the same, as this is
 * asked for on every notification update.
 */
fun Context.inAppLocales(): Context {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return this
    val chosen = AppCompatDelegate.getApplicationLocales()
    if (chosen.isEmpty) return this
    val tags = chosen.toLanguageTags()
    derived?.let { (key, context) -> if (key == tags) return context }
    // From the application context, so the cache holds no service.
    val base = applicationContext ?: this
    val configuration = Configuration(base.resources.configuration).apply {
        setLocales(LocaleList.forLanguageTags(tags))
    }
    return base.createConfigurationContext(configuration).also { derived = tags to it }
}

@Volatile
private var derived: Pair<String, Context>? = null

/** Forgets the derived context; the cache is per process, so a test starts from none. */
internal fun resetInAppLocalesCache() {
    derived = null
}

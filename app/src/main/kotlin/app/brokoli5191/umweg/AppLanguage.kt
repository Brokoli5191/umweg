package app.brokoli5191.umweg

import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import app.brokoli5191.umweg.core.design.R as DesignR

/**
 * The language the app's UI is shown in: `ui_language` from the resources Android picks for
 * the app's locales (the per-app language, or the system's). A system language without a
 * translation therefore yields English, like the UI. Search results, walking directions and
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
        val language = context.createConfigurationContext(configuration).getString(DesignR.string.ui_language)
        cached = tags to language
        return language
    }
}

/**
 * This context with the per-app language applied; itself when none is set. From Android 13 the
 * system does that for every context, before it only for AppCompat activities, so a service's
 * strings come out in the system language without this.
 */
fun Context.inAppLocales(): Context {
    val chosen = AppCompatDelegate.getApplicationLocales()
    if (chosen.isEmpty) return this
    val configuration = Configuration(resources.configuration).apply {
        setLocales(LocaleList.forLanguageTags(chosen.toLanguageTags()))
    }
    return createConfigurationContext(configuration)
}

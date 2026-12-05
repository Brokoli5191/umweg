package app.brokoli5191.umweg

import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import app.brokoli5191.umweg.feature.settings.AppLocales

/**
 * The per-app language through AppCompat (docs/SPEC.md, section 8): Android keeps it from
 * version 13 on, AppCompat's own file before (`autoStoreLocales` in the manifest). Setting it
 * recreates the screens in the new language; [onSelected] then runs, for what else shows it.
 */
class AppCompatLocales(private val onSelected: () -> Unit = {}) : AppLocales {
    override val selected: String?
        get() = AppCompatDelegate.getApplicationLocales().takeUnless { it.isEmpty }?.get(0)?.toLanguageTag()

    override fun select(tag: String?) {
        AppCompatDelegate.setApplicationLocales(
            if (tag == null) LocaleListCompat.getEmptyLocaleList() else LocaleListCompat.forLanguageTags(tag),
        )
        onSelected()
    }
}

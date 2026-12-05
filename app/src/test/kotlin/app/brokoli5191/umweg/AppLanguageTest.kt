package app.brokoli5191.umweg

import android.app.Application
import android.content.res.Configuration
import android.os.LocaleList
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import app.brokoli5191.umweg.core.design.R as DesignR
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** The language the services are asked for: always a plain code, also under the pseudo-locales. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class AppLanguageTest {
    private val context get() = RuntimeEnvironment.getApplication()

    @After
    fun reset() {
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.getEmptyLocaleList())
    }

    private fun language(tags: String): String {
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tags))
        return AppLanguage(context).current()
    }

    @Test
    fun aTranslatedLanguageIsUsed() {
        assertEquals("de", language("de"))
    }

    @Test
    fun aLanguageWithoutATranslationGivesEnglish() {
        assertEquals("en", language("tr"))
    }

    @Test
    fun thePseudoLocalesGiveEnglishNotTheirGarbledCode() {
        for (tag in listOf("en-XA", "ar-XB")) {
            val configuration = Configuration(context.resources.configuration).apply { setLocales(LocaleList.forLanguageTags(tag)) }
            val raw = context.createConfigurationContext(configuration).getString(DesignR.string.ui_language)
            // Where the resources of this build carry the pseudo-locales, the raw value is garbled.
            if (raw != "en") assertEquals("pseudo-localized $tag: $raw", false, Regex("[a-z]{2,3}").matches(raw))
            assertEquals(tag, "en", language(tag))
        }
    }
}

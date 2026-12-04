package app.brokoli5191.umweg

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The language setting offers every translation, each under the language it is written in. */
class UiLanguagesTest {
    private val designRes = repoRoot.resolve("core/design/src/main/res")

    /** `ui_language` of the resources in [folder]. */
    private fun uiLanguage(folder: String): String? =
        designRes.resolve("$folder/strings.xml").takeIf { it.isFile }?.readText()
            ?.let { Regex("""<string name="ui_language"[^>]*>([^<]+)</string>""").find(it)?.groupValues?.get(1) }

    @Test
    fun everyTranslationIsOfferedOnce() {
        val tags = BuildConfig.UI_LANGUAGES.toList()
        assertEquals(tags.distinct(), tags)
        assertTrue("English, the default resources, is missing: $tags", "en" in tags)
        val translated = designRes.listFiles().orEmpty().filter { it.name.startsWith("values-") && uiLanguage(it.name) != null }
        assertEquals(translated.size + 1, tags.size)
    }

    @Test
    fun eachLanguageNamesItselfAsTheLanguageTheUiAsksServicesFor() {
        for (tag in BuildConfig.UI_LANGUAGES) {
            val locale = Locale.forLanguageTag(tag)
            assertTrue("$tag is no language tag", locale.language.isNotEmpty())
            val folder = when {
                tag == "en" -> "values"
                locale.script.isNotEmpty() -> "values-b+" + tag.replace('-', '+')
                locale.country.isNotEmpty() -> "values-${locale.language}-r${locale.country}"
                else -> "values-${locale.language}"
            }
            assertEquals("ui_language of $folder", locale.language, uiLanguage(folder))
        }
    }
}

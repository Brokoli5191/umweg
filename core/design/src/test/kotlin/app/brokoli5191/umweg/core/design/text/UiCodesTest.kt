package app.brokoli5191.umweg.core.design.text

import org.junit.Assert.assertEquals
import org.junit.Test

/** The language and script codes of the UI resources, which pseudo-locales garble in debug builds. */
class UiCodesTest {
    @Test
    fun aPlainLanguageCodeIsKept() {
        for (code in listOf("en", "de", "fil", "tr")) assertEquals(code, plainLanguageCode(code))
    }

    @Test
    fun aGarbledLanguageCodeBecomesEnglish() {
        // What AAPT makes of "en" for en-XA and ar-XB (see the resource dump of a debug APK).
        assertEquals("en", plainLanguageCode("[éñ one]"))
        assertEquals("en", plainLanguageCode("‏‮en‬‏"))
        for (code in listOf("", "e", "EN", "En", "en-GB", "eng1", "english")) assertEquals(code, "en", plainLanguageCode(code))
    }

    @Test
    fun aPlainScriptCodeIsKept() {
        for (code in listOf("Latn", "Cyrl", "Grek", "Arab")) assertEquals(code, plainScriptCode(code))
    }

    @Test
    fun aGarbledScriptCodeBecomesLatin() {
        assertEquals("Latn", plainScriptCode("[Ľåţñ one]"))
        assertEquals("Latn", plainScriptCode("‏‮Latn‬‏"))
        for (code in listOf("", "latn", "LATN", "Lat", "Latin")) assertEquals(code, "Latn", plainScriptCode(code))
    }
}

package app.brokoli5191.umweg

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The app's text is in the hand font, through the theme's type roles (docs/SPEC.md, section 2,
 * "Typography"). No screen sets a font family of its own: families are named only where the
 * hand font is resolved (HandFont), where the type roles and the system-sans texts are made
 * (UmwegTypography) and by the wordmark (HandText). The system sans is used only where the SPEC
 * says: for the map's credits and for the license texts.
 */
class TypefaceTest {
    @Test
    fun `no screen sets a font family of its own`() {
        val offenders = matches(FONT_FAMILY).filterNot { it.file.name in FONT_PLACES }
        assertTrue("Font families set outside the theme:\n" + offenders.joinToString("\n"), offenders.isEmpty())
    }

    @Test
    fun `the system sans is used only for the map's credits and the license texts`() {
        val users = matches(SYSTEM_SANS).map { it.file.name }.toSet() - "UmwegTypography.kt"
        assertEquals(setOf("UmwegMap.kt", "LicensesScreen.kt"), users)
    }

    @Test
    fun `the checks recognize what they look for`() {
        assertEquals(3, listOf("style.copy(fontFamily = FontFamily.Serif)", "fontFamily=family", "FontFamily(Font(R.font.a))").count(FONT_FAMILY::containsMatchIn))
        assertEquals(0, listOf("val family: FontFamily", "import androidx.compose.ui.text.font.FontFamily", "typography.bodyLarge").count(FONT_FAMILY::containsMatchIn))
        assertEquals(1, listOf("style = SystemSans.licenseText", "an object SystemSans").count(SYSTEM_SANS::containsMatchIn))
    }

    private class Match(val file: File, val line: Int, val text: String) {
        override fun toString() = "${where(file, line)}: ${text.trim()}"
    }

    /** The lines of the UI sources [pattern] is found in. */
    private fun matches(pattern: Regex): List<Match> =
        uiSources().flatMap { file ->
            file.readLines().mapIndexedNotNull { i, text ->
                if (pattern.containsMatchIn(text)) Match(file, i + 1, text) else null
            }
        }

    private companion object {
        val FONT_PLACES = setOf("HandFont.kt", "UmwegTypography.kt", "HandText.kt")
        val FONT_FAMILY = Regex("""\bfontFamily\s*=|\bFontFamily\s*[.(]""")
        val SYSTEM_SANS = Regex("""\bSystemSans\.""")
    }
}

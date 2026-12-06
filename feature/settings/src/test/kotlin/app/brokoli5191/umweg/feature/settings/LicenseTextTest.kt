package app.brokoli5191.umweg.feature.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import app.brokoli5191.umweg.core.design.font.HandFont
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The license pages: part names wrap at their dots and colons, a license that is gone is not
 * shown blank, and a license's own text is in the system sans under headings in the hand font.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h640dp")
class LicenseTextTest {
    @get:Rule
    val compose = createComposeRule()

    private fun notice(id: String, name: String, vararg parts: String) =
        LicenseNotice(id, name, url = "https://example.org/$id", parts = parts.toList(), texts = emptyList())

    @Test
    fun aBreakIsAllowedAfterEachDotAndColon() {
        assertEquals("androidx.​customview:​poolingcontainer", "androidx.customview:poolingcontainer".breakable())
    }

    @Test
    fun aLongPartNameWrapsAtADotOrColonNotInsideAWord() {
        RuntimeEnvironment.setFontScale(2f)
        val part = "androidx.customview:poolingcontainer.lifecycle.extensions"
        compose.setContent {
            UmwegTheme { Box(Modifier.width(360.dp)) { LicenseScreen(notice("apache", "Apache License 2.0", part), onBack = {}) } }
        }
        // Screen readers get the plain name.
        compose.onNodeWithContentDescription(part).assertExists()
        val node = compose.onAllNodesWithText(part.breakable(), useUnmergedTree = true).fetchSemanticsNodes().single()
        val result = mutableListOf<TextLayoutResult>()
        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(result)
        val layout = result.single()
        val text = node.config[SemanticsProperties.Text].joinToString("") { it.text }
        assertTrue("wraps: ${layout.lineCount} line(s)", layout.lineCount > 1)
        for (line in 0 until layout.lineCount - 1) {
            val end = layout.getLineEnd(line)
            assertFalse("breaks inside a word at $end", text[end - 1].isLetterOrDigit() && text[end].isLetterOrDigit())
        }
    }

    @Test
    fun aLicensesOwnTextIsInTheSystemSansAndEverythingElseInTheHandFont() {
        val notice = LicenseNotice(
            "bsd", "BSD 2-Clause License", url = null, parts = listOf("Gestures", "Maps"),
            texts = listOf(
                NoticeText("# Maps notice\n\nCopyright (c) 2026 the Maps authors", parts = listOf("Maps")),
                NoticeText("Copyright (c) 2026 the Gestures authors", parts = listOf("Gestures")),
            ),
        )
        compose.setContent { UmwegTheme { LicenseScreen(notice, onBack = {}) } }
        for (text in listOf("Copyright (c) 2026 the Maps authors", "Copyright (c) 2026 the Gestures authors")) {
            assertEquals(text, FontFamily.Default, styleOf(text).fontFamily)
        }
        // The page's title and sections, the parts, and the headings, the text's own among them.
        for (text in listOf("bsd 2-clause license", "parts of the app", "Gestures and Maps", "full text", "Maps", "Gestures", "Maps notice")) {
            assertEquals(text, HandFont.family, styleOf(text).fontFamily)
        }
    }

    /** The style [text] is laid out in. */
    private fun styleOf(text: String): TextStyle {
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode()
            .config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
        return layouts.single().layoutInput.style
    }

    @Test
    fun aLicenseThatIsNoLongerThereGoesBackToTheList() {
        val state = mutableStateOf(SettingsUiState(version = "1.0.0", licenses = listOf(notice("apache", "Apache License 2.0", "a:b"))))
        compose.setContent {
            UmwegTheme { SettingsPages(state.value, NoActions, onLicensesShown = {}, onBack = {}) }
        }
        compose.onNodeWithText("Data and attribution").performScrollTo().performClick()
        compose.onNodeWithText("Open-source licenses").performScrollTo().performClick()
        compose.onNodeWithText("Apache License 2.0").performClick()
        compose.onNodeWithText("parts of the app").assertExists()

        // The list is read again and the license is not in it any more.
        state.value = state.value.copy(licenses = listOf(notice("mit", "MIT License", "c:d")))
        compose.waitForIdle()
        compose.onNodeWithText("parts of the app").assertDoesNotExist()
        compose.onAllNodesWithText("MIT License").assertCountEquals(1)
    }

    @Test
    fun aLicenseStillBeingReadIsWaitedFor() {
        val state = mutableStateOf(SettingsUiState(version = "1.0.0", licenses = listOf(notice("apache", "Apache License 2.0", "a:b"))))
        compose.setContent {
            UmwegTheme { SettingsPages(state.value, NoActions, onLicensesShown = {}, onBack = {}) }
        }
        compose.onNodeWithText("Data and attribution").performScrollTo().performClick()
        compose.onNodeWithText("Open-source licenses").performScrollTo().performClick()
        compose.onNodeWithText("Apache License 2.0").performClick()
        state.value = state.value.copy(licenses = null)
        compose.waitForIdle()
        // Not found only once the licenses are in: the page stays while they load.
        compose.onNodeWithText("Open-source licenses", ignoreCase = true).assertExists()
        compose.onAllNodesWithText("MIT License").assertCountEquals(0)
    }
}

private object NoActions : SettingsActions {
    override fun onAppearanceChange(appearance: app.brokoli5191.umweg.core.data.settings.Appearance) = Unit
    override fun onLanguageChange(tag: String?) = Unit
    override fun onIconChange(icon: LauncherIcon) = Unit
    override fun onCategoryShownChange(category: app.brokoli5191.umweg.core.wander.poi.Category, shown: Boolean) = Unit
}

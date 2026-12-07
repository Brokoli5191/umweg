package app.brokoli5191.umweg.feature.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import app.brokoli5191.umweg.core.data.settings.Appearance
import app.brokoli5191.umweg.core.design.theme.Palette
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import app.brokoli5191.umweg.core.wander.poi.Category
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Keyboard focus on the appearance choices (the chosen one has a pen line, the others none) adds
 * an ink ring outside the outline, in every look, and changes nothing inside it.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
class ChoiceFocusTest {
    @get:Rule
    val compose = createComposeRule()

    private val actions = object : SettingsActions {
        override fun onAppearanceChange(appearance: Appearance) = Unit
        override fun onLanguageChange(tag: String?) = Unit
        override fun onIconChange(icon: LauncherIcon) = Unit
        override fun onCategoryShownChange(category: Category, shown: Boolean) = Unit
    }

    @Test
    fun focusAddsAnInkRingOutsideTheChoiceInEveryLook() {
        var palette by mutableStateOf(Palette.Light)
        lateinit var inputMode: InputModeManager
        val state = SettingsUiState(loaded = true, appearance = Appearance.Light, languages = listOf("de", "en"))
        compose.setContent {
            inputMode = LocalInputModeManager.current
            UmwegTheme(palette) { SettingsScreen(state, actions, onOpen = {}, onBack = {}) }
        }
        compose.waitForIdle()
        compose.runOnIdle { inputMode.requestInputMode(InputMode.Keyboard) }
        for (look in Palette.entries) {
            palette = look
            compose.waitForIdle()
            // "light" is the chosen one, drawn with a pen line; "dark" is not.
            for (label in listOf("light", "dark")) {
                val delta = compose.focusDelta({ compose.onNode(hasText(label)) }, { compose.onNode(hasContentDescription("Back")) }, look.colors.ink, look.colors.paper, margin = 24)
                val b = compose.onNode(hasText(label)).fetchSemanticsNode().boundsInRoot
                assertInkRing("$look '$label'", delta, b.width + b.height, 2f)
            }
        }
    }
}

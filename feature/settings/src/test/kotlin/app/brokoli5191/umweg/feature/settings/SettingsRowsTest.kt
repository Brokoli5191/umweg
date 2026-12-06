package app.brokoli5191.umweg.feature.settings

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.brokoli5191.umweg.core.data.settings.Appearance
import app.brokoli5191.umweg.core.design.theme.Palette
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import app.brokoli5191.umweg.core.wander.poi.Category
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The hand-drawn radio buttons and switches are marks only: the rows are what is chosen and
 * switched, and read out as radio buttons and switches.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class SettingsRowsTest {
    @get:Rule
    val compose = createComposeRule()

    private val done = mutableListOf<String>()
    private val actions = object : SettingsActions {
        override fun onAppearanceChange(appearance: Appearance) {
            done += "appearance $appearance"
        }

        override fun onLanguageChange(tag: String?) {
            done += "language $tag"
        }

        override fun onIconChange(icon: LauncherIcon) = Unit

        override fun onCategoryShownChange(category: Category, shown: Boolean) {
            done += "$category $shown"
        }
    }

    private val radio = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)
    private val switch = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch)

    private fun show(state: SettingsUiState) {
        compose.setContent { UmwegTheme(Palette.Grey) { SettingsScreen(state, actions, onOpen = {}, onBack = {}) } }
    }

    @Test
    fun theLooksAreLightDarkAndGreyAndTheChosenOneIsSelected() {
        show(SettingsUiState(loaded = true, appearance = Appearance.Grey))
        compose.onNode(hasText("grey") and radio).assertIsSelected()
        compose.onNode(hasText("dark") and radio).assertIsNotSelected()
        compose.onNode(hasText("light") and radio).assertIsNotSelected().performClick()
        assertEquals(listOf("appearance Light"), done)
    }

    @Test
    fun aLanguageIsChosenByItsWholeRow() {
        show(SettingsUiState(loaded = true, languages = listOf("en", "de"), language = "de"))
        compose.onNode(hasText("Deutsch") and radio).assertIsSelected()
        compose.onNode(hasText("System language") and radio).assertIsNotSelected()
        compose.onNode(hasText("English") and radio).assertIsNotSelected().performClick()
        assertEquals(listOf("language en"), done)
    }

    @Test
    fun aCategoryIsSwitchedByItsWholeRow() {
        val hidden = SwitchableCategories.last()
        show(SettingsUiState(loaded = true, hidden = setOf(hidden)))
        val rows = compose.onAllNodes(switch and isToggleable())
        rows.assertCountEquals(SwitchableCategories.size)
        rows[SwitchableCategories.lastIndex].performScrollTo().assertIsOff()
        rows[0].performScrollTo().assertIsOn().performClick()
        assertEquals(listOf("${SwitchableCategories.first()} false"), done)
    }
}

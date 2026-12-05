package app.brokoli5191.umweg.feature.plan

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import app.brokoli5191.umweg.core.design.component.InkButton
import app.brokoli5191.umweg.core.design.component.InkSlider
import app.brokoli5191.umweg.core.design.text.HandTitle
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * On a Turkish phone the app shows English (there are no Turkish resources). Lowercasing with the
 * phone's locale would turn the "I" of "Index" into a dotless "ı"; the UI language is what counts.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "tr-w360dp-h640dp")
class UiLocaleCaseTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun theTitleIsLowercasedInTheUiLanguageNotThePhonesTurkish() {
        compose.setContent { UmwegTheme { HandTitle("Index") } }
        compose.onNodeWithText("index").assertExists()
    }

    @Test
    fun theButtonIsLowercasedInTheUiLanguage() {
        compose.setContent { UmwegTheme { InkButton("Index", onClick = {}, seed = 1) } }
        compose.onNodeWithText("index").assertExists()
    }

    @Test
    fun theSliderLabelsAreLowercasedInTheUiLanguage() {
        compose.setContent {
            UmwegTheme {
                InkSlider(
                    stops = listOf(0f, 1f),
                    selectedStop = 0,
                    onSelectedStopChange = {},
                    contentDescription = "Slider",
                    startLabel = "Index",
                    endLabel = "Inner Circle",
                    stopLabel = { "$it" },
                )
            }
        }
        compose.onNodeWithText("index", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("inner circle", useUnmergedTree = true).assertExists()
    }
}

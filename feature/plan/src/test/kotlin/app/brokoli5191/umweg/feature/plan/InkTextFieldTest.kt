package app.brokoli5191.umweg.feature.plan

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.dp
import app.brokoli5191.umweg.core.design.component.InkTextField
import app.brokoli5191.umweg.core.design.component.InkTextFieldDefaults
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The ink text field of core:design as the plan screen's search uses it: a text too long for it ends in an ellipsis,
 * drawn over the field while it has no focus. Text in scripts the hand font lacks is tested in core:design
 * (InkTextFieldScriptsTest).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h640dp")
class InkTextFieldTest {
    @get:Rule
    val compose = createComposeRule()

    private val long = "Bürgermeister-Schönfelder-Gedächtnisplatz am Alten Schlachthof"

    private fun setContent(text: String) {
        val state = TextFieldState(text)
        compose.setContent {
            UmwegTheme {
                Box(Modifier.width(180.dp)) { InkTextField(state, placeholder = "Where to?", modifier = Modifier.testTag("field")) }
            }
        }
    }

    @Test
    fun aTextTooLongForTheUnfocusedFieldEndsInAnEllipsisDrawnOverTheField() {
        setContent(long)
        // In the unmerged tree: the text field merges its children into itself.
        compose.onNodeWithTag(InkTextFieldDefaults.ElidedTextTag, useUnmergedTree = true).assertExists().assertWidthIsAtLeast(100.dp)
        // The field itself is still there, once, for screen readers and taps.
        compose.onAllNodesWithText(long).assertCountEquals(1)
    }

    @Test
    fun theFieldShowsItselfWhileItHasFocus() {
        setContent(long)
        compose.onNodeWithTag("field").requestFocus()
        compose.waitForIdle()
        compose.onNodeWithTag(InkTextFieldDefaults.ElidedTextTag, useUnmergedTree = true).assertDoesNotExist()
        compose.onAllNodesWithText(long).assertCountEquals(1)
    }

    @Test
    fun aTextThatFitsNeedsNoOverlay() {
        setContent("Fairground")
        compose.onNodeWithTag(InkTextFieldDefaults.ElidedTextTag, useUnmergedTree = true).assertDoesNotExist()
        compose.onAllNodesWithText("Fairground").assertCountEquals(1)
    }
}

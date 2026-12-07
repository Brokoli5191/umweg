package app.brokoli5191.umweg.core.design.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import app.brokoli5191.umweg.core.design.theme.Palette
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Keyboard focus on the pill buttons adds an ink ring outside the pen line, in every look, and
 * leaves everything inside the outline as it was (the pen line neither thins nor is covered).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
class InkButtonFocusTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun focusAddsAnInkRingOutsideThePenLineInEveryLook() {
        var palette by mutableStateOf(Palette.Light)
        lateinit var inputMode: InputModeManager
        compose.setContent {
            inputMode = LocalInputModeManager.current
            UmwegTheme(palette) {
                Column(Modifier.fillMaxSize().background(UmwegTheme.colors.paper).padding(32.dp)) {
                    InkButton("retry", onClick = {}, seed = 7)
                    Spacer(Modifier.height(96.dp))
                    InkButton("off we go", onClick = {}, seed = 11)
                }
            }
        }
        compose.waitForIdle()
        compose.runOnIdle { inputMode.requestInputMode(InputMode.Keyboard) }
        for (look in Palette.entries) {
            palette = look
            compose.waitForIdle()
            for ((label, other) in listOf("retry" to "off we go", "off we go" to "retry")) {
                val delta = compose.focusDelta({ compose.onNode(hasText(label)) }, { compose.onNode(hasText(other)) }, look.colors.ink, look.colors.paper, margin = 24)
                val b = compose.onNode(hasText(label)).fetchSemanticsNode().boundsInRoot
                assertInkRing("$look '$label'", delta, (b.width + b.height), 2f) // 2 * (w + h) px, in dp
            }
        }
    }
}

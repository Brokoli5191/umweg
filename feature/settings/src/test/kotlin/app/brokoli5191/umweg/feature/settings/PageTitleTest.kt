package app.brokoli5191.umweg.feature.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A page title wraps over lines on a narrow phone with a large font, and is not cut off. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h640dp")
class PageTitleTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun aLongTitleWrapsInsteadOfEndingInAnEllipsis() {
        RuntimeEnvironment.setFontScale(2f)
        val title = "open-source licenses and data and attribution"
        compose.setContent {
            UmwegTheme {
                Box(Modifier.width(360.dp)) {
                    SettingsPageFrame(title, onBack = {}, modifier = Modifier) {}
                }
            }
        }
        val result = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(title).fetchSemanticsNode().config
            .getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(result)
        val layout = result.single()
        assertTrue("wraps: ${layout.lineCount} line(s)", layout.lineCount > 1)
        assertFalse("ellipsized", (0 until layout.lineCount).any(layout::isLineEllipsized))
    }

    @Test
    fun aTitleWithNoLimitShowsAllOfIt() {
        RuntimeEnvironment.setFontScale(2f)
        val title = "Android Software Development Kit License and its many long and winding parts"
        compose.setContent {
            UmwegTheme {
                Box(Modifier.width(360.dp)) {
                    SettingsPageFrame(title, onBack = {}, modifier = Modifier, titleLines = Int.MAX_VALUE) {}
                }
            }
        }
        val result = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(title, ignoreCase = true).fetchSemanticsNode().config
            .getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(result)
        val layout = result.single()
        assertTrue("more than the usual 3 lines: ${layout.lineCount}", layout.lineCount > 3)
        assertFalse("ellipsized", (0 until layout.lineCount).any(layout::isLineEllipsized))
    }
}

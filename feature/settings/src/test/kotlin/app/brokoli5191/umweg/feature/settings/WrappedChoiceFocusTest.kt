package app.brokoli5191.umweg.feature.settings

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.umweg.core.data.settings.Appearance
import app.brokoli5191.umweg.core.design.theme.Palette
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import app.brokoli5191.umweg.core.wander.poi.Category
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The choices wrap at a narrow width, a large font and a long language (German, 320 dp, font
 * scale 2): the focus ring round one choice must not reach into the row below or above it, whose
 * pen line it would change, and must be whole wherever the page's scrolling leaves the choice.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "de-w320dp-h640dp-xhdpi")
class WrappedChoiceFocusTest {
    @get:Rule
    val compose = createComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private val actions = object : SettingsActions {
        override fun onAppearanceChange(appearance: Appearance) = Unit
        override fun onLanguageChange(tag: String?) = Unit
        override fun onIconChange(icon: LauncherIcon) = Unit
        override fun onCategoryShownChange(category: Category, shown: Boolean) = Unit
    }

    private fun root(): Bitmap = compose.onRoot().captureToImage().asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)

    private fun settle() {
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(2_000)
        compose.waitForIdle()
    }

    @Test
    fun aWrappedChoicesRingChangesNothingInTheNeighbouringChoices() {
        var palette by mutableStateOf(Palette.Light)
        var rtl by mutableStateOf(false)
        lateinit var inputMode: InputModeManager
        // The icon style is the chosen one in the second line: its pen line is what the first line's ring must not touch.
        val state = SettingsUiState(loaded = true, appearance = Appearance.Dark, languages = listOf("de", "en"), icons = LauncherIcon.entries, icon = LauncherIcon.Material)
        compose.setContent {
            inputMode = LocalInputModeManager.current
            CompositionLocalProvider(
                LocalDensity provides Density(LocalDensity.current.density, fontScale = 2f),
                LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
            ) {
                UmwegTheme(palette) { SettingsScreen(state, actions, onOpen = {}, onBack = {}) }
            }
        }
        settle()
        compose.runOnIdle { inputMode.requestInputMode(InputMode.Keyboard) }
        val locale = context.resources.configuration.locales[0]
        fun label(id: Int) = context.getString(id).lowercase(locale)
        val handDrawn = label(R.string.settings_icon_hand_drawn)
        val material = label(R.string.settings_icon_material)
        val back = context.getString(R.string.settings_back)
        var tested = 0
        for (direction in listOf(false, true)) {
            rtl = direction
            for (look in Palette.entries) {
                palette = look
                settle()
                // The two icon choices wrap onto separate lines at this width; if they stop doing so the test says it no longer tests that.
                val first = compose.onNode(hasText(handDrawn)).fetchSemanticsNode().boundsInRoot
                val second = compose.onNode(hasText(material)).fetchSemanticsNode().boundsInRoot
                assertTrue("the icon choices are expected on two lines: $first, $second", second.top >= first.bottom)
                for ((target, other) in listOf(handDrawn to material, material to handDrawn)) {
                    compose.onNode(hasText(target)).requestFocus()
                    settle()
                    compose.onNode(hasContentDescription(back)).requestFocus()
                    settle()
                    val before = root()
                    compose.onNode(hasText(target)).requestFocus()
                    settle()
                    val after = root()
                    val neighbour = compose.onNode(hasText(other)).fetchSemanticsNode().boundsInRoot
                    val mine = compose.onNode(hasText(target)).fetchSemanticsNode().boundsInRoot
                    val ink = look.colors.ink
                    var under = 0
                    for (y in mine.bottom.toInt() until minOf(after.height, mine.bottom.toInt() + 10)) {
                        for (x in mine.left.toInt() until mine.right.toInt()) {
                            val p = after.getPixel(x, y)
                            if (before.getPixel(x, y) != p && abs(((p shr 16) and 255) - (ink.red * 255).toInt()) <= 40 && abs(((p shr 8) and 255) - (ink.green * 255).toInt()) <= 40 && abs((p and 255) - (ink.blue * 255).toInt()) <= 40) under++
                        }
                    }
                    // Whole ring: half the choice's width in ink under it at the least, also where the focus scrolled it to the page's edge.
                    val needed = mine.width.toInt() / 2
                    var changed = 0
                    for (y in neighbour.top.toInt() until neighbour.bottom.toInt()) {
                        for (x in neighbour.left.toInt() until neighbour.right.toInt()) {
                            if (before.getPixel(x, y) != after.getPixel(x, y)) changed++
                        }
                    }
                    assertEquals("$look ${if (direction) "rtl" else "ltr"}: focus on '$target' changed pixels of '$other'", 0, changed)
                    assertTrue("$look ${if (direction) "rtl" else "ltr"}: '$target' has $under ring pixels under it, wanted $needed", under >= needed)
                    tested++
                }
            }
        }
        assertEquals(12, tested)
    }
}

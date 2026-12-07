package app.brokoli5191.umweg.core.design.component

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * [inkFocusRing] is a value of its three arguments: a caller that recomposes with the same ones
 * gets an equal modifier, so the ring's node is neither updated nor redrawn.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
class InkFocusRingModifierTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun ringsWithEqualArgumentsAreEqual() {
        val source = MutableInteractionSource()
        val a = Modifier.inkFocusRing(source, Color.Black, InkFocusShape.Pill(3))
        val b = Modifier.inkFocusRing(source, Color.Black, InkFocusShape.Pill(3))
        assertEquals(a, b)
        assertEquals(a.hashCode(), b.hashCode())
        assertNotEquals(a, Modifier.inkFocusRing(source, Color.Black, InkFocusShape.Pill(4)))
        assertNotEquals(a, Modifier.inkFocusRing(source, Color.White, InkFocusShape.Pill(3)))
        assertNotEquals(a, Modifier.inkFocusRing(MutableInteractionSource(), Color.Black, InkFocusShape.Pill(3)))
    }

    @Test
    fun recomposingACallerWithTheSameArgumentsGivesTheSameRing() {
        // Equal modifiers keep the ring's node as it is: no update, no redraw, no new registration.
        // (A draw counter cannot show it here: capturing the image redraws everything.)
        val rings = mutableListOf<Modifier>()
        var tick by mutableIntStateOf(0)
        compose.setContent {
            val source = remember { MutableInteractionSource() }
            val round = tick
            val ring = Modifier.inkFocusRing(source, Color.Black, InkFocusShape.Circle)
            SideEffect { rings += ring }
            Box(Modifier.size(48.dp + round.dp).then(ring))
        }
        repeat(3) {
            compose.runOnIdle { tick++ }
            compose.waitForIdle()
        }
        assertEquals(4, rings.size)
        assertEquals(1, rings.toSet().size)
    }
}

package app.brokoli5191.umweg.core.design.component

import android.graphics.Bitmap
import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.brokoli5191.umweg.core.design.marks
import app.brokoli5191.umweg.core.design.theme.Palette
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * What is typed into an [InkTextField] in a script the hand font lacks is drawn at Material's body
 * size, as the field's suggestions are, by an output transformation that only adds size spans:
 * the field's text, cursor, selection, placeholder and the IME's composition stay as they were.
 * The words are made up or plain words.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "en-w360dp-h640dp-xhdpi")
class InkTextFieldScriptsTest {
    @get:Rule
    val compose = createComposeRule()

    private val density get() = RuntimeEnvironment.getApplication().resources.displayMetrics.density

    /** Material's body size, which the field's text (bodyLarge) sets letters the hand font lacks at. */
    private val smaller = SpanStyle(fontSize = 16.sp)

    private lateinit var view: View

    /** The field over [state] and, under it, [reference] at Material's body size in the system's font, on one line. */
    private fun show(state: TextFieldState, reference: String = "") {
        compose.setContent {
            view = LocalView.current
            UmwegTheme(Palette.Light) {
                Column(Modifier.fillMaxSize().background(UmwegTheme.colors.paper).padding(16.dp)) {
                    InkTextField(state, placeholder = "Where to?", modifier = Modifier.fillMaxWidth().testTag("field"))
                    Text(reference, Modifier.padding(top = 24.dp).testTag("material"), style = Typography().bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        compose.waitForIdle()
    }

    private fun field(): SemanticsNode = compose.onNodeWithTag("field").fetchSemanticsNode()

    /** The field, without its rule (its lowest 2 dp), where its text and placeholder are drawn. */
    private fun fieldArea(): Rect = field().boundsInRoot.let { it.copy(bottom = it.bottom - 2 * density) }

    /** How tall the marks in [area] are, px, from the highest to the lowest. */
    private fun inkHeight(area: Rect): Int = compose.marks(area).lines.let { it.last().last - it.first().first + 1 }

    /** The layout the field draws its text with. */
    private fun layout(): TextLayoutResult = mutableListOf<TextLayoutResult>().also { field().config[SemanticsActions.GetTextLayoutResult].action!!(it) }.single()

    private fun pixels(area: Rect): IntArray {
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
        val left = area.left.toInt()
        val top = area.top.toInt()
        val width = area.width.toInt()
        val height = area.height.toInt()
        return IntArray(width * height).also { bitmap.getPixels(it, 0, width, left, top, width, height) }
    }

    @Test
    fun typedGreekIsDrawnAtMaterialsBodySize() {
        // "A bridge of stone"
        val typed = "Γέφυρα από πέτρα"
        show(TextFieldState(typed), reference = typed)
        val drawn = inkHeight(fieldArea())
        val material = compose.onNodeWithTag("material").fetchSemanticsNode().boundsInRoot.let { inkHeight(it.copy(top = it.top - 8 * density, bottom = it.bottom + 8 * density)) }
        assertTrue("the typed Greek letters, $drawn px from top to bottom, as tall as at Material's body size, $material px", abs(drawn - material) <= 2)
    }

    @Test
    fun anUnfocusedFieldElidesALongGreekTextAtMaterialsBodySize() {
        // "Kelmarinis Square and Valtou Street, by the old bridge": longer than the field is wide.
        val text = "Πλατεία Κελμαρίνης και Οδός Βάλτου, δίπλα στην παλιά γέφυρα"
        show(TextFieldState(text), reference = text)
        // Unfocused, the field shows its text elided, drawn by a text over it.
        compose.onNodeWithTag(InkTextFieldDefaults.ElidedTextTag, useUnmergedTree = true).assertIsDisplayed()
        val drawn = inkHeight(fieldArea())
        val material = compose.onNodeWithTag("material").fetchSemanticsNode().boundsInRoot.let { inkHeight(it.copy(top = it.top - 8 * density, bottom = it.bottom + 8 * density)) }
        assertTrue("the elided Greek letters, $drawn px from top to bottom, as tall as at Material's body size, $material px", abs(drawn - material) <= 2)
    }

    @Test
    fun theSelectionAndTheCursorStayWhereTheyAre() {
        val state = TextFieldState("Kelmarin שלום")
        show(state)
        compose.onNodeWithTag("field").performTextInputSelection(TextRange(9, 13))
        compose.waitForIdle()
        assertEquals(TextRange(9, 13), state.selection)
        assertEquals(TextRange(9, 13), field().config[SemanticsProperties.TextSelectionRange])
        // The text is the text: only a span sets the Hebrew word smaller.
        assertEquals("Kelmarin שלום", field().config[SemanticsProperties.EditableText].text)
        assertEquals(listOf(AnnotatedString.Range(smaller, 9, 13)), layout().layoutInput.text.spanStyles)
        // Typing replaces the selection, and the cursor ends after what was typed.
        compose.onNodeWithTag("field").performTextInput("Ufer")
        compose.waitForIdle()
        assertEquals("Kelmarin Ufer", state.text.toString())
        assertEquals(TextRange(13), state.selection)
        assertEquals(emptyList<AnnotatedString.Range<SpanStyle>>(), layout().layoutInput.text.spanStyles)
    }

    @Test
    fun thePlaceholderShowsOnAnEmptyFieldAsBefore() {
        val state = TextFieldState("")
        show(state)
        val area = fieldArea()
        val empty = pixels(area)
        assertTrue("an empty field draws its placeholder", compose.marks(area).lines.isNotEmpty())
        state.setTextAndPlaceCursorAtEnd("שלום")
        compose.waitForIdle()
        assertTrue("a field with text draws no placeholder", !pixels(area).contentEquals(empty))
        state.clearText()
        compose.waitForIdle()
        assertTrue("emptied again, the field draws its placeholder as it did", pixels(area).contentEquals(empty))
    }

    @Test
    fun anImesCompositionIsUnderlinedAndSetAtTheFallbacksSize() {
        val state = TextFieldState("Kelmarin ")
        show(state)
        compose.onNodeWithTag("field").requestFocus()
        compose.waitForIdle()
        val connection = view.onCreateInputConnection(EditorInfo())
        assertNotNull("the focused field takes input", connection)
        connection.setComposingText("שלום", 1)
        compose.waitForIdle()
        assertEquals("Kelmarin שלום", state.text.toString())
        assertEquals(TextRange(9, 13), state.composition)
        val composing = layout().layoutInput.text.spanStyles
        assertTrue("the composition is underlined: $composing", AnnotatedString.Range(SpanStyle(textDecoration = TextDecoration.Underline), 9, 13) in composing)
        assertTrue("the composing Hebrew is set smaller: $composing", AnnotatedString.Range(smaller, 9, 13) in composing)
        connection.finishComposingText()
        compose.waitForIdle()
        assertNull(state.composition)
        assertEquals(listOf(AnnotatedString.Range(smaller, 9, 13)), layout().layoutInput.text.spanStyles)
    }
}

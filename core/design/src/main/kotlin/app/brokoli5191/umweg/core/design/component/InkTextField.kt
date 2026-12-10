package app.brokoli5191.umweg.core.design.component

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.hintText
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.brokoli5191.umweg.core.design.text.DataText
import app.brokoli5191.umweg.core.design.text.rememberDataTextOutput
import app.brokoli5191.umweg.core.design.text.rememberUiLocale
import app.brokoli5191.umweg.core.design.theme.UmwegTheme

/**
 * A one-line text field drawn as a single ink rule, no box (docs/SPEC.md, section 2). The
 * placeholder is written like a title, in a title style and lowercase; what the user types
 * is body text, as typed. The rule turns pen-blue while the field has focus.
 *
 * Screen readers get the placeholder as the field's hint, so they still name the field once
 * something is typed into it.
 *
 * A text too long for the field is cut off by the field itself, through a letter, with no
 * ellipsis. While the field has no focus, such a text is shown by a line of text over the field
 * instead, which ends in an ellipsis; the field stays in place, invisible, so a tap still goes to
 * it and screen readers still read it, once. With focus, the field itself shows again.
 */
@Composable
fun InkTextField(
    state: TextFieldState,
    placeholder: String,
    modifier: Modifier = Modifier,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    onKeyboardAction: KeyboardActionHandler? = null,
    interactionSource: MutableInteractionSource? = null,
) {
    val colors = UmwegTheme.colors
    val interactions = interactionSource ?: remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    val locale = rememberUiLocale()
    var elided by remember { mutableStateOf(false) }
    val textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.ink)
    BasicTextField(
        state = state,
        modifier = modifier.semantics { hintText = placeholder },
        textStyle = textStyle,
        keyboardOptions = keyboardOptions,
        onKeyboardAction = onKeyboardAction,
        lineLimits = TextFieldLineLimits.SingleLine,
        interactionSource = interactions,
        cursorBrush = SolidColor(colors.pen),
        // Letters the hand font lacks at the fallback font's own size, as in the field's suggestions.
        outputTransformation = rememberDataTextOutput(textStyle),
        decorator = TextFieldDecorator { field ->
            Row(
                Modifier
                    .defaultMinSize(minHeight = InkTextFieldDefaults.MinHeight)
                    .drawBehind {
                        val width = (if (focused) InkTextFieldDefaults.FocusedRule else InkTextFieldDefaults.Rule).toPx()
                        val y = size.height - width / 2
                        drawLine(if (focused) colors.pen else colors.rule, Offset(0f, y), Offset(size.width, y), width)
                    }
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (leading != null) {
                    leading()
                    Spacer(Modifier.width(10.dp))
                }
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (state.text.isEmpty()) {
                        Text(
                            text = placeholder.lowercase(locale),
                            // Said as the hint already.
                            modifier = Modifier.clearAndSetSemantics {},
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.inkMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    val overlay = !focused && state.text.isNotEmpty()
                    Box(Modifier.alpha(if (overlay && elided) 0f else 1f)) { field() }
                    if (overlay) {
                        // Laid out always, to find out whether the text fits; drawn only when it does not.
                        DataText(
                            text = state.text.toString(),
                            modifier = Modifier
                                .alpha(if (elided) 1f else 0f)
                                // The field says it once; the tag is for tests, and only on while the text is drawn.
                                .clearAndSetSemantics { if (elided) testTag = InkTextFieldDefaults.ElidedTextTag },
                            style = MaterialTheme.typography.bodyLarge,
                            color = colors.ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            onTextLayout = { elided = it.hasVisualOverflow },
                        )
                    }
                }
                if (trailing != null) trailing()
            }
        },
    )
}

object InkTextFieldDefaults {
    val MinHeight = 52.dp
    val Rule = 1.2.dp
    val FocusedRule = 1.8.dp

    /** Test tag of the text drawn over an unfocused field whose text does not fit (see [InkTextField]); absent otherwise. */
    const val ElidedTextTag = "ink-text-field-elided"
}

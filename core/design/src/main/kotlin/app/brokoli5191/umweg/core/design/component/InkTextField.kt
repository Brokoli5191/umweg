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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.hintText
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.brokoli5191.umweg.core.design.theme.UmwegTheme

/**
 * A one-line text field drawn as a single ink rule, no box (docs/SPEC.md, section 2). The
 * placeholder is written like a title, in the title font and lowercase; what the user types
 * is body text. The rule turns pen-blue while the field has focus.
 *
 * Screen readers get the placeholder as the field's hint, so they still name the field once
 * something is typed into it.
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
    val locale = LocalConfiguration.current.locales[0]
    BasicTextField(
        state = state,
        modifier = modifier.semantics { hintText = placeholder },
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.ink),
        keyboardOptions = keyboardOptions,
        onKeyboardAction = onKeyboardAction,
        lineLimits = TextFieldLineLimits.SingleLine,
        interactionSource = interactions,
        cursorBrush = SolidColor(colors.pen),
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
                    field()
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
}

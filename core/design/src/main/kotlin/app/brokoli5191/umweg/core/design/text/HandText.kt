package app.brokoli5191.umweg.core.design.text

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import app.brokoli5191.umweg.core.design.R
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import app.brokoli5191.umweg.core.design.font.HandFont
import app.brokoli5191.umweg.core.design.theme.UmwegTheme

/**
 * A title in the title font, written in lowercase. Lowercasing uses the UI locale, and is a
 * no-op for scripts without case.
 */
@Composable
fun HandTitle(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.titleLarge,
    color: Color = UmwegTheme.colors.ink,
    maxLines: Int = Int.MAX_VALUE,
) {
    val locale = LocalConfiguration.current.locales[0]
    Text(
        text = text.lowercase(locale),
        modifier = modifier.semantics { heading() },
        style = style,
        color = color,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}

/** The wordmark: the app name set in the hand font, lowercase, with a trailing period. */
@Composable
fun Wordmark(modifier: Modifier = Modifier, color: Color = UmwegTheme.colors.ink) {
    Text(
        text = stringResource(R.string.wordmark),
        modifier = modifier.semantics { heading() },
        style = WordmarkStyle,
        color = color,
        maxLines = 1,
    )
}

/** Always the hand font: the wordmark is Latin, whatever the UI script. */
private val WordmarkStyle = TextStyle(
    fontFamily = HandFont.family,
    fontWeight = FontWeight.Normal,
    fontSynthesis = FontSynthesis.None,
    fontSize = (28f * HandFont.SIZE_SCALE).sp,
    lineHeight = (36f * HandFont.SIZE_SCALE).sp,
)

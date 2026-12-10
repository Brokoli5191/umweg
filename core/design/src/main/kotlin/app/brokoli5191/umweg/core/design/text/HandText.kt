package app.brokoli5191.umweg.core.design.text

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import app.brokoli5191.umweg.core.design.R
import app.brokoli5191.umweg.core.design.stop.uiListLocale
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import app.brokoli5191.umweg.core.design.font.HandFont
import app.brokoli5191.umweg.core.design.theme.HAND_TEXT_LINE_HEIGHT
import app.brokoli5191.umweg.core.design.theme.HAND_TITLE_LINE_HEIGHT
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import java.util.Locale

/**
 * The locale for changing the case of text: the language the UI is shown in (the `ui_language`
 * resource), not the phone's, which can lack a translation. On a Turkish phone the app shows
 * English, and Turkish casing would turn "I" into a dotless "\u0131", which the hand font may lack.
 */
@Composable
fun rememberUiLocale(): Locale {
    val configured = LocalConfiguration.current.locales[0]
    val language = uiLanguageCode()
    return remember(configured, language) { uiListLocale(configured, language) }
}

/**
 * A title, written in lowercase in a title style. Lowercasing uses the UI locale
 * ([rememberUiLocale]), and is a no-op for scripts without case.
 *
 * Titles have no hyphens: Android hyphenates eagerly, also where a break at a space would do.
 * Only a title with a word wider than its line gets them, so that the word breaks at a hyphen
 * and not at any letter. That is found out by laying the title out without hyphens first: when
 * a line ends inside a word, hyphens go on for this text at this width (the first frame shows
 * the plain break). Intrinsic measurements, which a title in a row may meet, ask for no layout
 * and are not affected.
 *
 * With a limited [maxLines] the lines break greedily, not balanced, so that the visible lines
 * carry as much of the title as they can.
 */
@Composable
fun HandTitle(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.titleLarge,
    color: Color = UmwegTheme.colors.ink,
    maxLines: Int = Int.MAX_VALUE,
) {
    val locale = rememberUiLocale()
    val lowercase = text.lowercase(locale)
    val resources = LocalResources.current
    // The lines of a title lie closer than Material's only where the hand font draws every letter.
    val lines = remember(lowercase, style) { style.titleLines(HandFont.covers(lowercase, resources)) }
    // The width (px) at which hyphens are on; null while a layout has not found them needed.
    var hyphenatedAt by remember(lowercase) { mutableStateOf<Int?>(null) }
    val hyphenate = hyphenatedAt != null
    val limited = maxLines != Int.MAX_VALUE
    Text(
        // Letters the hand font lacks (a name in another script) at the fallback font's own size.
        text = rememberDataText(lowercase, style),
        modifier = modifier.semantics { heading() },
        style = lines.copy(
            hyphens = if (hyphenate) Hyphens.Auto else Hyphens.None,
            // Only the high-quality strategies hyphenate; the simple one is the greedy one.
            lineBreak = if (limited && !hyphenate) LineBreak.Simple else if (hyphenate && limited) LineBreak.Paragraph else style.lineBreak,
        ),
        color = color,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        onTextLayout = { layout ->
            val width = layout.layoutInput.constraints.maxWidth
            val at = hyphenatedAt
            when {
                at == null -> if (layout.breaksInsideWord(lowercase)) hyphenatedAt = width
                // A new width: find out again, without hyphens.
                at != width -> hyphenatedAt = null
            }
        },
    )
}

/**
 * [this] title style for a title whose letters are, or are not, all [covered] by the hand font.
 * The hand font's title roles set their lines HAND_TITLE_LINE_HEIGHT apart, which clears its own
 * lowercase letters and no others: a letter it lacks (Thai, Devanagari, Vietnamese letters with
 * stacked marks) comes from the system's fallback font, whose marks reach further, and lines
 * that close would touch. Such a title takes what 1.1.0 gave its role: Material's line height at the
 * hand font's size, and not less than the font's line box. Any other style (a fallback font's, or one that is not a lowercase title
 * role) is as it is.
 *
 * Tibetan over Tibetan reaches across even that line from font scale 1.3 on, its marks being at
 * Material's size: in a two-line titleLarge title the two lines' marks reach 9 px into each other
 * at 1.3 and 25 px at 2.0 (xhdpi), where some touch. Material's own Tibetan text, in the system's
 * font at its sizes and lines, overlaps more.
 */
internal fun TextStyle.titleLines(covered: Boolean): TextStyle {
    if (covered || fontFamily != HandFont.family || kotlin.math.abs(lineHeight.value - fontSize.value * HAND_TITLE_LINE_HEIGHT) > 0.01f) return this
    val role = MaterialTitles.firstOrNull { kotlin.math.abs(it.fontSize.value * HandFont.SIZE_SCALE - fontSize.value) < 0.01f } ?: return this
    // As in 1.1.0: Material's line height, but never closer than the font's own line box (the large display roles' are).
    return copy(lineHeight = maxOf(role.lineHeight.value * HandFont.SIZE_SCALE, fontSize.value * HAND_TEXT_LINE_HEIGHT).sp)
}

/** The roles that are lowercase titles in the hand font, as Material sets them. */
private val MaterialTitles = Typography().let {
    listOf(it.displayLarge, it.displayMedium, it.displaySmall, it.headlineLarge, it.headlineMedium, it.headlineSmall, it.titleLarge, it.titleMedium)
}

/**
 * Whether a line ends inside a word of [text], not at a space or a hyphen: a word wider than the
 * line was broken at a letter. The last line is not looked at, nor is the one an ellipsis ends.
 */
internal fun TextLayoutResult.breaksInsideWord(text: String): Boolean {
    for (line in 0 until lineCount - 1) {
        val end = getLineEnd(line)
        if (end <= 0 || end >= text.length) continue
        val before = text[end - 1]
        val after = text[end]
        if (before.isLetterOrDigit() && after.isLetterOrDigit()) return true
    }
    return false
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

/** Always the hand font, and left to right: the wordmark is Latin, whatever the UI script. */
private val WordmarkStyle = TextStyle(
    fontFamily = HandFont.family,
    fontWeight = FontWeight.Normal,
    fontSynthesis = FontSynthesis.None,
    fontSize = (28f * HandFont.SIZE_SCALE).sp,
    lineHeight = (36f * HandFont.SIZE_SCALE).sp,
    textDirection = TextDirection.Content,
)

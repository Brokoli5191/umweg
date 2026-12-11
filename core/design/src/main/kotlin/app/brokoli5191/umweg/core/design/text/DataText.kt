package app.brokoli5191.umweg.core.design.text

import android.icu.lang.UCharacter
import android.icu.lang.UProperty
import android.icu.text.BreakIterator
import android.icu.util.ULocale
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp
import app.brokoli5191.umweg.core.design.font.HandCoverage
import app.brokoli5191.umweg.core.design.font.HandFont
import kotlin.math.roundToInt

/*
 * Data text in the hand font: a place's name, a description or inscription, an address, a street
 * in a walking instruction, what a person types. It can hold letters the hand font lacks (Hebrew,
 * Greek, Thai, an emoji), which the system's fallback font draws. The hand font is set larger than
 * Material's sizes, its letters being small for their size (HandFont.SIZE_SCALE); a fallback font
 * set that large comes out about half as large again as the handwriting around it. So each run the
 * fallback font draws is set at its own size: the size it has where it is the UI's font
 * (HandFont.forScript), Material's, in sp, which the system enlarges at a larger font scale as it
 * enlarges Material's text. App strings in the UI's language are in a script the hand font covers
 * and need none of this; they find no run and get no span.
 */

/**
 * The runs of [text] (start inclusive, end exclusive, in chars) to set at the fallback font's
 * size, in the order of the text:
 * - each grapheme cluster with a character the hand font lacks that the text stack draws from a
 *   font: the fallback font draws the whole cluster ("e" with a combining accent the hand font
 *   lacks is the fallback's, "e" included; a text-style selector, U+FE0E, leaves its base to the
 *   hand font). That holds for a sign as for a letter: a pound sign, a bullet or an emoji is set
 *   as the fallback font sets it where it is the UI's font. A space is drawn from a font too, if
 *   without ink: a narrow no-break or thin space the hand font lacks is the fallback's, and so
 *   are a zero-width space and a tab. Bidi marks and isolates, joiners and a soft hyphen need no
 *   font, and other format characters (a word joiner) are in no font of the system's, which
 *   leaves them to the hand font: none of these makes a run;
 * - after a letter the hand font lacks, the punctuation the text stack draws on in that letter's
 *   font when the font has it: `! , - . : ; ?`, the hyphens U+2010 and U+2011 and the no-break
 *   spaces, directly after it or past a joiner or a soft hyphen, not past a space or a bidi mark
 *   or isolate ([breaksLayout]). A Greek comma is Roboto's, as the Greek is. After a sign, an
 *   emoji or a space the hand font lacks, punctuation is left to the hand font: the text stack
 *   lays out each run on its own and chooses its fonts afresh after it, so the exclamation mark
 *   after a narrow no-break space, which it would otherwise draw on in the fallback font, is the
 *   hand font's again, at its size;
 * - a stretch without letters (digits, punctuation, signs, spaces, bidi marks, joiners) whose
 *   nearest letters, before and after it in its paragraph, are letters the hand font lacks, or
 *   one is and the paragraph starts or ends on the other side: the space between two Hebrew
 *   words, the year in a Hebrew sentence, the number after a Greek street. The hand font draws
 *   its digits there at the size of the letters around them, where its own size would stand
 *   them half as tall again as those letters;
 * - both marks of a pair of brackets or quotation marks at one size, the size of what they
 *   enclose ([pairMarks]).
 *
 * Next to the hand font's letters, its digits and punctuation keep its size, also beside a sign
 * it lacks (the minutes and seconds of an angle, a numero sign). Empty where the hand font draws
 * all of the text, which is found without looking at clusters.
 */
internal fun fallbackRuns(text: String, coverage: HandCoverage): List<TextRange> {
    if (!lacksAny(text, coverage)) return emptyList()
    // The grapheme clusters: cluster i runs from bounds[i] to bounds[i + 1].
    val bounds = IntArray(text.length + 1)
    val kinds = ByteArray(text.length)
    var count = 0
    val clusters = BreakIterator.getCharacterInstance(ULocale.ROOT)
    clusters.setText(text)
    var end = clusters.next()
    while (end != BreakIterator.DONE) {
        kinds[count] = kind(text, bounds[count], end, coverage)
        bounds[++count] = end
        end = clusters.next()
    }
    val inRun = BooleanArray(count) { kinds[it] == OTHER_LETTER || kinds[it] == OTHER_SIGN }
    // Each stretch without letters, from i to j, between the letters (or paragraph edges) around it.
    var i = 0
    while (i < count) {
        if (kinds[i] == LETTER || kinds[i] == OTHER_LETTER || kinds[i] == BREAK) {
            i++
            continue
        }
        var j = i
        while (j < count && kinds[j] != LETTER && kinds[j] != OTHER_LETTER && kinds[j] != BREAK) j++
        val before = if (i > 0) kinds[i - 1] else BREAK
        val after = if (j < count) kinds[j] else BREAK
        if (before != LETTER && after != LETTER && (before == OTHER_LETTER || after == OTHER_LETTER)) {
            for (k in i until j) inRun[k] = true
        }
        i = j
    }
    for (k in 0 until count) {
        if (kinds[k] != OTHER_LETTER) continue
        // The sticky punctuation after the letter, also past what needs no font, up to a break.
        var next = k + 1
        var last = k
        while (next < count && (kinds[next] == STICKY || kinds[next] == CARRIED) && !breaksLayout(text, bounds[next], bounds[next + 1])) {
            if (kinds[next] == STICKY) last = next
            next++
        }
        for (m in k + 1..last) inRun[m] = true
    }
    pairMarks(text, bounds, kinds, count, inRun)
    val runs = mutableListOf<TextRange>()
    var start = -1
    for (k in 0..count) {
        val on = k < count && inRun[k]
        if (on && start < 0) start = bounds[k]
        if (!on && start >= 0) {
            runs += TextRange(start, bounds[k])
            start = -1
        }
    }
    return runs
}

// What a cluster is, for fallbackRuns.
private const val OTHER_LETTER: Byte = 0 // a letter, with a character the hand font lacks
private const val OTHER_SIGN: Byte = 1 // no letter, with a character the hand font lacks: a sign, another script's digit, an emoji, a thin space
private const val LETTER: Byte = 2 // the hand font's, with a letter
private const val STICKY: Byte = 3 // the hand font's, punctuation or a no-break space the text stack keeps in the font before it
private const val SIGN: Byte = 4 // the hand font's, without a letter: digits, punctuation, signs, a space
private const val CARRIED: Byte = 5 // in no font, drawn on in the font before it: a bidi mark or isolate, a joiner
private const val NOTHING: Byte = 6 // in no font of the system's, so the hand font's, without ink: a word joiner
private const val BREAK: Byte = 7 // ends a line or paragraph

/**
 * What Android's text stack (Minikin) draws in the font of the character before it when that font
 * has it, instead of in the first font that has it: its sticky allow-list, the punctuation and
 * no-break spaces of it that a hand font could have.
 */
private const val STICKY_PUNCTUATION = "!,-.:;?\u00A0\u2010\u2011\u202F"

/** What the cluster from [start] to [end] is: see the constants above. */
private fun kind(text: String, start: Int, end: Int, coverage: HandCoverage): Byte {
    var drawn = false
    var carried = false
    var lacking = false
    var letter = false
    var i = start
    while (i < end) {
        val point = text.codePointAt(i)
        i += Character.charCount(point)
        when {
            isBreak(point) -> return BREAK
            // A text-style selector asks for the base's own font, which draws the base as it is.
            point == TEXT_STYLE || carriesOn(point) -> carried = true
            inNoFont(point) -> Unit
            else -> {
                drawn = true
                if (!coverage.has(point)) lacking = true
                if (Character.isLetter(point)) letter = true
            }
        }
    }
    return when {
        lacking -> if (letter) OTHER_LETTER else OTHER_SIGN
        !drawn -> if (carried) CARRIED else NOTHING
        letter -> LETTER
        end - start == 1 && text[start] in STICKY_PUNCTUATION -> STICKY
        else -> SIGN
    }
}

private const val TEXT_STYLE = 0xFE0E

/**
 * What the text stack needs no font for and draws on in the font before it (Minikin's
 * doesNotNeedFontSupport, but for the variation selectors, which go with their base): a soft
 * hyphen, a grapheme joiner, the joiners, the bidi marks, embeddings and isolates, a byte order
 * mark.
 */
private fun carriesOn(point: Int): Boolean = when (point) {
    0x00AD, 0x034F, 0x061C, 0xFEFF, in 0x200C..0x200F, in 0x202A..0x202E, in 0x2066..0x2069 -> true
    else -> false
}

/**
 * Any other format character, which no font of the system's has (a word joiner, an invisible
 * operator): the text stack draws it in the first font, the hand font, without ink. Not the
 * zero-width space, which the system's sans has, as it has a tab and the spaces the hand font
 * lacks.
 */
private fun inNoFont(point: Int): Boolean = point != ZERO_WIDTH_SPACE && Character.getType(point) == Character.FORMAT.toInt()

private const val ZERO_WIDTH_SPACE = 0x200B

/**
 * Whether the text stack lays out the text before and after the cluster from [start] to [end]
 * apart, choosing the fonts of each part afresh (Minikin's word breaks for layout): a space, the
 * spaces U+2000 to U+200A and U+3000, and, from Android 12, the bidi marks, embeddings and
 * isolates. Punctuation after it is not drawn on in the font before it.
 */
private fun breaksLayout(text: String, start: Int, end: Int): Boolean {
    for (i in start until end) {
        when (text[i].code) {
            0x20, in 0x2000..0x200A, 0x3000, 0x200E, 0x200F, in 0x202A..0x202E, in 0x2066..0x2069 -> return true
        }
    }
    return false
}

private fun isBreak(point: Int): Boolean = when (point) {
    '\n'.code, '\r'.code, 0x0B, 0x0C, 0x85, 0x2028, 0x2029 -> true
    else -> false
}

/**
 * Sets both marks of each pair of brackets or quotation marks at one size, the size of what they
 * enclose, where the runs found so far ([inRun], by cluster) would part them: of a name in
 * another script in brackets after a word of the hand font's, at the paragraph's end, the
 * stretches leave "(" at the hand font's size and take ")" along with the name. A pair is set at
 * the fallback font's size, with all it encloses, where every letter it encloses is (without
 * letters: every digit and sign). A pair with a mark the hand font lacks is the fallback font's,
 * at its size, whatever it encloses. Else both marks keep the hand font's size, and so does the
 * punctuation the text stack draws on in the closing one's font right after it (the full stop
 * after a bracket around words in two scripts); the digits and spaces after that stay with the
 * letters they lead to (the number between a bracket ending in a Greek name and a Greek word). A
 * pair within a pair is decided after it.
 *
 * Brackets pair as the Unicode bidi algorithm pairs them (Bidi_Paired_Bracket), quotation marks by
 * the marks that close each opening one in the languages that use it ([QUOTES]). A quotation mark
 * opens where no letter or digit stands before it and closes where none follows it, so that an
 * apostrophe pairs with nothing.
 */
private fun pairMarks(text: String, bounds: IntArray, kinds: ByteArray, count: Int, inRun: BooleanArray) {
    for (pair in markPairs(text, bounds, kinds, count).sortedBy { it.first }) {
        val open = pair.first
        val close = pair.last
        if (kinds[open] == OTHER_SIGN || kinds[close] == OTHER_SIGN) {
            inRun[open] = true
            inRun[close] = true
            continue
        }
        when (enclosesFallback(text, bounds, kinds, inRun, open, close)) {
            true -> for (m in open..close) inRun[m] = true
            false -> {
                inRun[open] = false
                if (inRun[close]) {
                    inRun[close] = false
                    // The punctuation drawn on in the closing mark's font, past what needs no font, goes with it.
                    var next = close + 1
                    while (next < count && inRun[next] && (kinds[next] == STICKY || kinds[next] == CARRIED)) inRun[next++] = false
                }
            }
            null -> Unit
        }
    }
}

/** The pairs of brackets and quotation marks, by cluster (the opening one to the closing one), each within a paragraph. */
private fun markPairs(text: String, bounds: IntArray, kinds: ByteArray, count: Int): List<IntRange> {
    val pairs = mutableListOf<IntRange>()
    // The marks still open, the innermost last, and what closes each.
    val opened = IntArray(MAX_OPEN)
    val closers = arrayOfNulls<String>(MAX_OPEN)
    var depth = 0
    for (k in 0 until count) {
        if (kinds[k] == BREAK) {
            depth = 0
            continue
        }
        val point = text.codePointAt(bounds[k])
        // Only a mark on its own, not one with a combining mark on it; all of them are in the BMP.
        if (point > 0xFFFF || bounds[k] + 1 != bounds[k + 1]) continue
        val closes: Boolean
        val closedBy: String?
        when (UCharacter.getIntPropertyValue(point, UProperty.BIDI_PAIRED_BRACKET_TYPE)) {
            UCharacter.BidiPairedBracketType.OPEN -> {
                closes = false
                closedBy = UCharacter.getBidiPairedBracket(point).toChar().toString()
            }
            UCharacter.BidiPairedBracketType.CLOSE -> {
                closes = true
                closedBy = null
            }
            else -> {
                val quote = QUOTES[point.toChar()] ?: continue
                closes = !isWordy(text, bounds, kinds, count, k + 1)
                closedBy = if (isWordy(text, bounds, kinds, count, k - 1)) null else quote
            }
        }
        if (closes) {
            var i = depth - 1
            while (i >= 0 && closers[i]!!.indexOf(point.toChar()) < 0) i--
            if (i >= 0) {
                pairs += opened[i]..k
                depth = i
                continue
            }
        }
        if (closedBy != null && depth < MAX_OPEN) {
            opened[depth] = k
            closers[depth] = closedBy
            depth++
        }
    }
    return pairs
}

/**
 * Whether what the clusters [open] and [close] enclose is set at the fallback font's size: all
 * its letters, or, without letters, all its digits and signs. Null where it holds none of these.
 */
private fun enclosesFallback(text: String, bounds: IntArray, kinds: ByteArray, inRun: BooleanArray, open: Int, close: Int): Boolean? {
    var letters = 0
    var handLetters = 0
    var signs = 0
    var handSigns = 0
    for (m in open + 1 until close) {
        when (kinds[m]) {
            LETTER -> {
                letters++
                handLetters++
            }
            OTHER_LETTER -> letters++
            SIGN, STICKY, OTHER_SIGN -> if (!isBlank(text.codePointAt(bounds[m]))) {
                signs++
                if (!inRun[m]) handSigns++
            }
        }
    }
    return when {
        letters > 0 -> handLetters == 0
        signs > 0 -> handSigns == 0
        else -> null
    }
}

/** Whether cluster [k] of the paragraph starts with a letter or a digit. */
private fun isWordy(text: String, bounds: IntArray, kinds: ByteArray, count: Int, k: Int): Boolean =
    k in 0 until count && kinds[k] != BREAK && Character.isLetterOrDigit(text.codePointAt(bounds[k]))

private fun isBlank(point: Int): Boolean = Character.isWhitespace(point) || Character.isSpaceChar(point) || point == ZERO_WIDTH_SPACE

/** How many brackets can be open at once, as in the Unicode bidi algorithm; those beyond are left unpaired. */
private const val MAX_OPEN = 63

/**
 * The quotation marks, each with the marks that close it where it opens a quotation: “…” and
 * ‘…’ (English), „…“ and ‚…‘ (German), „…” (Polish, Hungarian), ”…” and ’…’ (Swedish, Finnish),
 * «…» (French, Russian), »…« and ›…‹ (German), »…» (Swedish), and the typewriter's "…" and '…'.
 */
private val QUOTES: Map<Char, String> = mapOf(
    '"' to "\"",
    '\'' to "'",
    '\u201C' to "\u201D", // “ ”
    '\u201E' to "\u201C\u201D", // „ “ ”
    '\u201D' to "\u201D", // ” ”
    '\u2018' to "\u2019", // ‘ ’
    '\u201A' to "\u2018\u2019", // ‚ ‘ ’
    '\u2019' to "\u2019", // ’ ’
    '\u00AB' to "\u00BB", // « »
    '\u00BB' to "\u00AB\u00BB", // » « »
    '\u2039' to "\u203A", // ‹ ›
    '\u203A' to "\u2039\u203A", // › ‹ ›
)

/** Whether the hand font lacks a character of [text] that is drawn from a font: one look per character. */
private fun lacksAny(text: String, coverage: HandCoverage): Boolean {
    var i = 0
    while (i < text.length) {
        val point = text.codePointAt(i)
        if (!coverage.has(point) && point != TEXT_STYLE && !carriesOn(point) && !inNoFont(point) && !isBreak(point)) return true
        i += Character.charCount(point)
    }
    return false
}

/**
 * [text] with each run the hand font does not draw ([fallbackRuns]) set at [size], as a span: the
 * text, its other spans (a language, say) and its semantics stay as they are. A run under a size
 * of the text's own (a span of [text] with a font size), in part or in whole, takes the fallback
 * font's share of the size it is set at instead (an em size), all of it: also where it reaches
 * past that span, where at a larger font scale the share comes out smaller than Material's size
 * ([fallbackSize]). No caller passes a text with size spans. [text] itself where there is no
 * such run, or where [coverage] is unknown (null): then nothing changes.
 */
internal fun fallbackSized(text: AnnotatedString, coverage: HandCoverage?, size: TextUnit): AnnotatedString {
    if (coverage == null) return text
    val runs = fallbackRuns(text.text, coverage)
    if (runs.isEmpty()) return text
    val sized = SpanStyle(fontSize = size)
    val share = SpanStyle(fontSize = FALLBACK_SHARE)
    return buildAnnotatedString {
        append(text)
        for (run in runs) {
            val ownSize = text.spanStyles.any { it.item.fontSize.isSpecified && it.start < run.end && run.start < it.end }
            addStyle(if (ownSize) share else sized, run.start, run.end)
        }
    }
}

/**
 * The size the fallback font is set at in [this] style: Material's size for the role, the hand
 * font's size divided by its enlargement ([HandFont.SIZE_SCALE]), in sp. So at a larger font
 * scale the system enlarges it as it enlarges Material's text, which is by less the larger the
 * size; a share of the hand font's size would be enlarged as little as the hand font's larger
 * size is, and come out smaller than Material's. A style whose size is not in sp (unspecified,
 * or relative) gets the same share of whatever size its text is set at. Null for a style that is
 * not the hand font's: an override font or the system sans is set at Material's sizes already,
 * and so is what falls back from it.
 */
internal fun TextStyle.fallbackSize(): TextUnit? = when {
    !HandFont.sets(this) -> null
    // To a hundredth of an sp, so that Material's sizes come out whole (24, not 24.000002).
    fontSize.isSp -> ((fontSize.value / HandFont.SIZE_SCALE * 100f).roundToInt() / 100f).sp
    else -> FALLBACK_SHARE
}

/** The fallback font's size as a share of the hand font's: Material's size at the default font scale. */
private val FALLBACK_SHARE = (1f / HandFont.SIZE_SCALE).em

/** The hand font's coverage, read once for the app ([HandFont.coverage]); null while it is unknown. */
@Composable
internal fun rememberHandCoverage(): HandCoverage? {
    val resources = LocalResources.current
    return remember(resources) { HandFont.coverage(resources) }
}

/** [text] as [DataText] sets it in [style], made once per text and style. */
@Composable
fun rememberDataText(text: String, style: TextStyle): AnnotatedString {
    val coverage = rememberHandCoverage()
    val size = style.fallbackSize()
    return remember(text, coverage, size) { if (size == null) AnnotatedString(text) else fallbackSized(AnnotatedString(text), coverage, size) }
}

/** [text] (with its spans) as [DataText] sets it in [style], made once per text and style. */
@Composable
fun rememberDataText(text: AnnotatedString, style: TextStyle): AnnotatedString {
    val coverage = rememberHandCoverage()
    val size = style.fallbackSize()
    return remember(text, coverage, size) { if (size == null) text else fallbackSized(text, coverage, size) }
}

/**
 * What a person types into a text field in [style], set as [DataText] sets it: an output
 * transformation that only adds size spans, so the field's text, cursor, selection and the IME's
 * composition stay where they are (a span moves no offset). Null where nothing would change: a
 * style that is not the hand font's, or the hand font's coverage unknown.
 */
@Composable
fun rememberDataTextOutput(style: TextStyle): OutputTransformation? {
    val coverage = rememberHandCoverage()
    val size = style.fallbackSize()
    return remember(coverage, size) {
        if (coverage == null || size == null) {
            null
        } else {
            val sized = SpanStyle(fontSize = size)
            OutputTransformation {
                for (run in fallbackRuns(asCharSequence().toString(), coverage)) addStyle(sized, run.start, run.end)
            }
        }
    }
}

/**
 * Text from the data in the hand font, as [Text] draws it, with each run of letters the hand font
 * lacks at the fallback font's own size ([fallbackRuns], [fallbackSize]); see the top of this file.
 */
@Composable
fun DataText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    onTextLayout: (TextLayoutResult) -> Unit = {},
) {
    Text(rememberDataText(text, style), modifier, color = color, overflow = overflow, maxLines = maxLines, onTextLayout = onTextLayout, style = style)
}

/** [DataText] for a text with spans of its own, such as the language it is written in. */
@Composable
fun DataText(
    text: AnnotatedString,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    onTextLayout: (TextLayoutResult) -> Unit = {},
) {
    Text(rememberDataText(text, style), modifier, color = color, overflow = overflow, maxLines = maxLines, onTextLayout = onTextLayout, style = style)
}

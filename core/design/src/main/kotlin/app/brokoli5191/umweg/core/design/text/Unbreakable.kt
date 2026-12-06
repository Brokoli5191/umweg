package app.brokoli5191.umweg.core.design.text

/**
 * Names up to this long are kept whole, longer ones only in part (see [unbreakable]). It is about
 * what fits on one line at the largest font scale (2.0) on a 360 dp window, less the margins:
 * "CC BY-SA 4.0" (12) stays whole, "SIL Open Font License 1.1" (25) does not fit and would
 * otherwise break at any letter.
 */
const val UNBREAKABLE_WHOLE_LIMIT = 16

/**
 * A license name that does not break over two lines: no-break spaces and no-break hyphens
 * ("CC BY-SA 4.0"). The no-break hyphen (U+2011) is in the hand font (it draws the hyphen), so it
 * could stand in a string resource; but licenses come from the city packs and the sources as plain
 * text too, so names are passed to the strings as arguments and made here, all alike.
 *
 * A name longer than [UNBREAKABLE_WHOLE_LIMIT] can be wider than a line, and one made wholly
 * unbreakable then breaks at any letter. Of such a name the hyphens stay no-break, and only the
 * last word (the version: "License 1.1") is joined to the one before it; the other spaces stay
 * where a line can end.
 */
fun String.unbreakable(): String {
    val hyphensKept = replace('-', '‑')
    if (length <= UNBREAKABLE_WHOLE_LIMIT) return hyphensKept.replace(' ', ' ')
    val lastSpace = hyphensKept.lastIndexOf(' ')
    if (lastSpace < 0) return hyphensKept
    return hyphensKept.replaceRange(lastSpace, lastSpace + 1, " ")
}

private val HyphenBetweenLetters = Regex("(?<=\\p{L})-(?=\\p{L})")

/**
 * [this] with a zero-width space after each hyphen between letters ("Nussbaum-Weitzenegger"), so
 * that a long name can break after the hyphen. In text set without hyphenation
 * ([androidx.compose.ui.text.style.Hyphens.None]) Android sees no place to break after a hyphen
 * and breaks the word at any letter instead; automatic hyphenation would break names at other
 * places than their own. For what is displayed only: keep the original for search and speech.
 */
fun String.breakableAtHyphens(): String = replace(HyphenBetweenLetters, "-\u200B")

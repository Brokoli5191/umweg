package app.brokoli5191.umweg.core.wander.poi

/**
 * The text a sheet shows: an inscription flows, any other text is as it is.
 *
 * An inscription is written as the plaque sets it, one line per row, so its line breaks come
 * from the plaque's width and not from the sentence. On a phone the rows are wider or narrower
 * than the plaque's, and a hard break after a row that wrapped reads like a paragraph in the
 * middle of a sentence. Done on the way out, not when the tags are read, so that places already
 * in the cache (kept for up to seven days, with their breaks as the tags had them) are fixed too.
 */
fun Text.flowed(): Text = if (inscription) copy(value = flowInscription(value)) else this

/**
 * An inscription with the plaque's line breaks (a newline, or `|`) turned into spaces, except
 * - after a line that ends a sentence (`.`, `!`, `?`, `…`, also when a closing quote or bracket
 *   follows it), but not after a capitalized abbreviation of one or two letters ("Dr.", "J."),
 * - between two lines of different writing direction (the last strong letter of the line before
 *   and the first of the next say which: a Hebrew line, then a German one),
 * - after a line with no letter in it (a date, a year), when the next line begins with a capital:
 *   a heading and its date, or a date and the name that goes with it, are separate rows, and
 * - at a paragraph break (an empty line, or `||`), which stays one empty line.
 *
 * A line that ends in a letter and a hyphen is a word the plaque split: it is joined without a
 * space, and the hyphen goes where the next line begins in lowercase ("Sammel-" "wohnungen"),
 * and stays where it begins with a capital ("Hans-" "Peter").
 *
 * The spaces around a break go. A line without a strong letter (digits, signs) goes with the
 * line before it for the direction.
 *
 * Rules were chosen against 673 real inscriptions of one city, with 389 of their breaks
 * labelled by hand (see docs/DATA_SOURCES.md). They cannot tell a list of names from a sentence:
 * where the plaque wraps one name per row, the names flow into one line. Nor can they tell a
 * suspended hyphen from a split word: "Haupt-" "und Nebengebäude" becomes "Hauptund Nebengebäude"
 * (not in the 673; a fix would need a word list of the language).
 */
fun flowInscription(inscription: String): String =
    inscription.replace("\r\n", "\n").replace('\r', '\n').replace("||", "\n\n").replace('|', '\n')
        .split('\n').map { it.trim() }
        .fold(mutableListOf(mutableListOf<String>())) { paragraphs, line ->
            if (line.isEmpty()) {
                if (paragraphs.last().isNotEmpty()) paragraphs.add(mutableListOf())
            } else {
                paragraphs.last().add(line)
            }
            paragraphs
        }
        .filter { it.isNotEmpty() }
        .joinToString("\n\n") { flowParagraph(it) }

private fun flowParagraph(lines: List<String>): String {
    val out = StringBuilder(lines.first())
    var direction = lastDirection(lines.first())
    for (i in 1 until lines.size) {
        val before = lines[i - 1]
        val next = lines[i]
        val nextDirection = firstDirection(next)
        val turns = direction != null && nextDirection != null && direction != nextDirection
        val keeps = turns || endsSentence(before) || (before.none { it.isLetter() } && startsWithCapital(next))
        when {
            keeps -> out.append('\n')
            splitWord(before, next) -> {
                // The hyphen of a compound stays ("Hans-Peter"), that of a split word goes.
                if (next.first().isLowerCase()) out.setLength(out.length - 1)
            }
            else -> out.append(' ')
        }
        out.append(next)
        direction = lastDirection(next) ?: direction
    }
    return out.toString()
}

private val CLOSERS = "\"'”’»›)]}“‘".toSet()
private val ENDS = setOf('.', '!', '?', '…')

private fun endsSentence(line: String): Boolean {
    val end = line.trimEnd { it in CLOSERS || it.isWhitespace() }
    val last = end.lastOrNull() ?: return false
    return last in ENDS && !(last == '.' && endsInInitials(end))
}

/** "Dr." and "J.": a capital, at most one more letter in lowercase, and a stop, after a space or at the start. */
private fun endsInInitials(end: String): Boolean {
    val word = end.dropLast(1).takeLastWhile { it.isLetter() }
    if (word.length !in 1..2) return false
    val before = end.length - 2 - word.length
    return (before < 0 || end[before].isWhitespace()) && word.first().isUpperCase() && word.drop(1).all { it.isLowerCase() }
}

/** The line ends in a letter and a hyphen, and the next begins with a letter: a word the plaque split. */
private fun splitWord(line: String, next: String): Boolean {
    val t = line.trimEnd()
    return t.length >= 2 && t.last() in HYPHENS && t[t.length - 2].isLetter() && next.first().isLetter()
}

private val HYPHENS = setOf('-', '\u2010')

private fun startsWithCapital(line: String): Boolean = line.firstOrNull { it.isLetterOrDigit() }?.let { it.isLetter() && it.isUpperCase() } == true

/** Whether the first strong letter of [line] is written right to left; null for a line without one. */
private fun firstDirection(line: String): Boolean? = line.firstNotNullOfOrNull(::strongDirection)

/** The same for the last one: where the line ends is where the next begins. */
private fun lastDirection(line: String): Boolean? = line.reversed().firstNotNullOfOrNull(::strongDirection)

private fun strongDirection(c: Char): Boolean? = when (Character.getDirectionality(c)) {
    Character.DIRECTIONALITY_LEFT_TO_RIGHT -> false
    Character.DIRECTIONALITY_RIGHT_TO_LEFT, Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC -> true
    else -> null
}

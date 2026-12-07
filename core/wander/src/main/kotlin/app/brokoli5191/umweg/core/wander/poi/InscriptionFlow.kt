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
 * An inscription with the plaque's line breaks (a newline, or `|`)
 * turned into spaces, except
 * - after a line that ends a sentence (`.`, `!`, `?`, `…`, also when a closing quote or bracket
 *   follows it),
 * - between two lines of different writing direction (the first strong letter of each line says
 *   which: a Hebrew line, then a German one), and
 * - at a paragraph break (an empty line, or `||`), which stays one empty line.
 *
 * The spaces around a break go. A line without a letter (digits, signs) goes with the line
 * before it for the direction.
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
    var direction = direction(lines.first())
    for (i in 1 until lines.size) {
        val next = lines[i]
        val nextDirection = direction(next)
        val change = direction != null && nextDirection != null && direction != nextDirection
        out.append(if (change || endsSentence(lines[i - 1])) '\n' else ' ').append(next)
        direction = nextDirection ?: direction
    }
    return out.toString()
}

private val CLOSERS = "\"'”’»›)]}“‘".toSet()
private val ENDS = setOf('.', '!', '?', '…')

private fun endsSentence(line: String): Boolean = line.trimEnd { it in CLOSERS || it.isWhitespace() }.lastOrNull()?.let { it in ENDS } == true

/** Whether the first strong letter of [line] is written right to left; null for a line without one. */
private fun direction(line: String): Boolean? {
    for (c in line) {
        when (Character.getDirectionality(c)) {
            Character.DIRECTIONALITY_LEFT_TO_RIGHT -> return false
            Character.DIRECTIONALITY_RIGHT_TO_LEFT, Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC -> return true
        }
    }
    return null
}

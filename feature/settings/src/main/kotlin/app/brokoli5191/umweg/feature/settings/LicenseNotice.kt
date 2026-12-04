package app.brokoli5191.umweg.feature.settings

/**
 * An entry of the open-source licenses page: a license and the parts of the app under it, or the
 * notices of the open-source code inside Google Play services. Make notices off the main thread:
 * their texts are split into paragraphs as they are made.
 *
 * @property id the same in every build: the license's SPDX identifier, for instance.
 * @property name the license's name; empty for [NoticeKind.PlayServicesParts], which the page
 *   names itself.
 * @property url where the license can be read.
 * @property parts the libraries, and the font, under it, by name.
 * @property texts the license with the notices its parts ask to ship; empty where the app ships
 *   no text and links to [url] instead.
 */
data class LicenseNotice(
    val id: String,
    val name: String,
    val url: String?,
    val parts: List<String>,
    val texts: List<NoticeText>,
    val kind: NoticeKind = NoticeKind.License,
)

/** What a [LicenseNotice] is. */
enum class NoticeKind {
    /** A license, and the libraries under it. */
    License,

    /** The open-source code inside Google Play services, with the notices it comes with. */
    PlayServicesParts,
}

/**
 * A text of a [LicenseNotice].
 *
 * @property parts what the text is for, where a notice has several texts; else empty.
 */
data class NoticeText(val text: String, val parts: List<String> = emptyList()) {
    /** [text] for the screen. */
    val paragraphs: List<LicenseParagraph> = licenseParagraphs(text)
}

/** A paragraph of a license text, as the license page shows it. */
sealed interface LicenseParagraph {
    data class Heading(val text: String) : LicenseParagraph

    data class Body(val text: String) : LicenseParagraph

    /** A line between two texts. */
    data object Rule : LicenseParagraph
}

/**
 * [text] as paragraphs for a narrow screen. Blank lines part them; the line breaks inside one,
 * which only kept the text within 80 columns, go, except before a list item. Some libraries
 * write their license files in Markdown: headings, rules and links are read, code fences left out.
 */
fun licenseParagraphs(text: String): List<LicenseParagraph> {
    val paragraphs = mutableListOf<LicenseParagraph>()
    val lines = mutableListOf<String>()
    fun endParagraph() {
        if (lines.isEmpty()) return
        val body = StringBuilder()
        for (line in lines) {
            if (body.isNotEmpty()) body.append(if (ListItem.containsMatchIn(line)) '\n' else ' ')
            body.append(line)
        }
        paragraphs += LicenseParagraph.Body(body.toString())
        lines.clear()
    }
    for (raw in text.lineSequence()) {
        val line = raw.trim().replace(MarkdownLink, "$1")
        when {
            line.isEmpty() || line.startsWith(CODE_FENCE) -> endParagraph()
            RuleLine.matches(line) -> {
                endParagraph()
                paragraphs += LicenseParagraph.Rule
            }
            HeadingStart.containsMatchIn(line) -> {
                endParagraph()
                paragraphs += LicenseParagraph.Heading(line.replace(HeadingStart, "").trimEnd('#', ' '))
            }
            else -> lines += line
        }
    }
    endParagraph()
    return paragraphs
}

private const val CODE_FENCE = "```"

/** "- ", "* ", "1. ", "2) ", "(a) " */
private val ListItem = Regex("""^([-*+•]|\d{1,3}[.)]|\([0-9a-zA-Z]{1,4}\))\s""")

private val HeadingStart = Regex("""^#{1,6}\s+""")

private val RuleLine = Regex("""^([-=*_])\1{2,}$""")

/** A Markdown link to a page, which keeps its words. */
private val MarkdownLink = Regex("""\[([^\]\n]+)]\((?:https?|mailto):[^)\s]*\)""")

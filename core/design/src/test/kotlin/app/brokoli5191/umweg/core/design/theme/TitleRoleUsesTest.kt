package app.brokoli5191.umweg.core.design.theme

import app.brokoli5191.umweg.core.design.repoRoot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The display, headline, titleLarge and titleMedium roles set their lines [HAND_TITLE_LINE_HEIGHT]
 * apart, which clears lowercase letters only (see its documentation). This keeps a new use of
 * them from being mixed-case text by accident: a use of one of these roles written out as
 * `typography.<role>` or `type.<role>` must be an argument of a `HandTitle(` call (which
 * lowercases), or of a call that has a `.lowercase(` in it, or be listed here with why it is
 * safe. A failure is a question to answer, not a rule to dodge: lowercase the text, use a body
 * role, or add the use below with the reason.
 *
 * It does not catch what is not written out: Material's own defaults (an AlertDialog's title is
 * headlineSmall, a TopAppBar's titleLarge), a role held in a variable or another name, or a
 * `.lowercase(` in the same call for some other text.
 */
class TitleRoleUsesTest {
    private val role = Regex("""\b(typography|type)\.(display(Large|Medium|Small)|headline(Large|Medium|Small)|titleLarge|titleMedium)\b""")

    /** Uses that are not lowercased text, with why they are safe: file name, then the text of the line. */
    private val digitsOnOneLine = listOf(
        // The distance to the next turn, "120 m": digits and a unit, one line (maxLines = 1).
        "NavigateScreen.kt" to "headlineSmall.copy(fontWeight = FontWeight.Medium, fontFeatureSettings = TABULAR)",
        // The time left, "12:40": digits, one line.
        "NavigateScreen.kt" to "numbers(type.titleLarge)",
    )

    @Test
    fun everyUseOfALowercaseTitleRoleIsALowercaseTitleOrListed() {
        val unexplained = mutableListOf<String>()
        val sources = repoRoot.walkTopDown()
            .onEnter { it.name !in setOf("build", ".git", ".gradle", "test", "androidTest") }
            .filter { file ->
                val path = file.path.replace('\\', '/')
                file.isFile && file.extension == "kt" && ("/src/main/" in path || "/src/debug/" in path)
            }
            .toList()
        assertTrue("sources found: ${sources.size}", sources.size > 50)
        var uses = 0
        for (file in sources) {
            val text = file.readText()
            for (match in role.findAll(text)) {
                val line = text.substring(0, match.range.first).count { it == '\n' } + 1
                val lineText = text.lines()[line - 1]
                if (lineText.trimStart().startsWith("*") || lineText.trimStart().startsWith("//")) continue
                uses++
                val call = enclosingCall(text, match.range.first)
                val ok = call != null && (call.name == "HandTitle" || ".lowercase(" in call.text) ||
                    digitsOnOneLine.any { (name, listed) -> file.name == name && listed in lineText }
                if (!ok) unexplained += "${file.name}:$line: ${lineText.trim()}"
            }
        }
        assertTrue("uses found: $uses", uses >= 8)
        assertEquals("a lowercase-title role used for text that may have capitals:\n" + unexplained.joinToString("\n"), emptyList<String>(), unexplained)
    }

    private class Call(val name: String, val text: String)

    /** The call whose parentheses hold [at]: its name and everything between them; null at the top. */
    private fun enclosingCall(text: String, at: Int): Call? {
        var depth = 0
        var open = -1
        for (i in at - 1 downTo 0) {
            when (text[i]) {
                ')' -> depth++
                '(' -> if (depth == 0) { open = i; break } else depth--
            }
        }
        if (open < 0) return null
        var close = open + 1
        depth = 0
        while (close < text.length) {
            when (text[close]) {
                '(' -> depth++
                ')' -> if (depth == 0) break else depth--
            }
            close++
        }
        val name = text.substring(0, open).takeLastWhile { it.isLetterOrDigit() || it == '_' }
        return Call(name, text.substring(open + 1, close.coerceAtMost(text.length)))
    }
}

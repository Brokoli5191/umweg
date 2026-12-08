package app.brokoli5191.umweg.core.design.theme

import app.brokoli5191.umweg.core.design.repoRoot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The display, headline, titleLarge and titleMedium roles set their lines [HAND_TITLE_LINE_HEIGHT]
 * apart, which clears lowercase letters only (see its documentation). This keeps a new use of
 * them from being mixed-case text by accident: a use of one of these roles must be a HandTitle
 * (which lowercases), follow a `.lowercase(` call, or be listed here with why it is safe. A
 * failure here is a question to answer, not a rule to dodge: lowercase the text, use a body role,
 * or add the use below with the reason.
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
            val lines = file.readLines()
            lines.forEachIndexed { i, line ->
                if (!role.containsMatchIn(line) || line.trimStart().startsWith("*") || line.trimStart().startsWith("//")) return@forEachIndexed
                uses++
                val before = lines.subList(maxOf(0, i - 6), i + 1).joinToString("\n")
                val ok = "HandTitle(" in before || ".lowercase(" in before || digitsOnOneLine.any { (name, text) -> file.name == name && text in line }
                if (!ok) unexplained += "${file.name}:${i + 1}: ${line.trim()}"
            }
        }
        assertTrue("uses found: $uses", uses >= 8)
        assertEquals("a lowercase-title role used for text that may have capitals:\n" + unexplained.joinToString("\n"), emptyList<String>(), unexplained)
    }
}

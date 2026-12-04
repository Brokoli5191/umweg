package app.brokoli5191.umweg

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * No user-visible string literals in Compose text calls (docs/SPEC.md, section 8): every
 * `Text(...)`-like call in the UI modules must take its text from resources or data.
 * Lint's HardcodedText only covers XML layouts, hence this test.
 */
class HardcodedTextTest {
    @Test
    fun `no string literal is passed to a text composable`() {
        val sources = UI_MODULES.flatMap { module ->
            repoRoot.resolve("$module/src/main").walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
        }
        assertTrue("no Kotlin sources found", sources.isNotEmpty())
        val offenders = sources.flatMap { file ->
            val text = file.readText()
            LITERAL_TEXT_CALL.findAll(text).map { match ->
                val line = text.substring(0, match.range.first).count { it == '\n' } + 1
                "${file.relativeTo(repoRoot).invariantSeparatorsPath}:$line: ${match.value.trim()}"
            }.toList()
        }
        assertTrue("String literals in text calls:\n" + offenders.joinToString("\n"), offenders.isEmpty())
    }

    @Test
    fun `the check recognizes literal text calls`() {
        val bad = listOf(
            """Text("Hallo")""",
            """Text(text = "Hallo")""",
            "Text(\n    \"Hallo\",\n)",
            """HandTitle("wohin?")""",
            """BasicText(text = "${'$'}minutes min")""",
        )
        val good = listOf(
            """Text(stringResource(R.string.title))""",
            """Text(text = poi.name)""",
            """HandTitle(text = stringResource(R.string.where_to))""",
        )
        assertEquals(bad.size, bad.count { LITERAL_TEXT_CALL.containsMatchIn(it) })
        assertEquals(0, good.count { LITERAL_TEXT_CALL.containsMatchIn(it) })
    }

    private companion object {
        val UI_MODULES = listOf("app", "core/design", "feature/plan", "feature/navigate", "feature/settings")

        /** `Text(`, `BasicText(`, `HandTitle(` …, whose text argument starts with a string literal. */
        val LITERAL_TEXT_CALL = Regex("""\b\w*(Text|Title)\s*\(\s*(text\s*=\s*)?"""")
    }
}

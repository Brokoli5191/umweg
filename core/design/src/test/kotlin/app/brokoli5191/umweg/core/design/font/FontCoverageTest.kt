package app.brokoli5191.umweg.core.design.font

import app.brokoli5191.umweg.core.design.repoRoot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The hand font must cover every character of every shipped strings.xml (docs/SPEC.md,
 * section 2). A language written in another script must name an override font in
 * [HandFont.overrides] (and docs/ASSETS.md) instead.
 */
class FontCoverageTest {
    private val cmap = TrueTypeCmap.read(repoRoot.resolve("design/font/hand_regular.ttf"))
    private val files = StringResourceFile.findAll(repoRoot)

    @Test
    fun `hand font covers every character of the shipped strings`() {
        assertTrue("no strings.xml found under ${repoRoot.path}", files.isNotEmpty())
        val scripts = declaredScripts()
        val problems = mutableListOf<String>()
        for ((qualifier, group) in files.groupBy { it.qualifier }) {
            val script = scripts[qualifier] ?: scripts[group.first().languageQualifier] ?: scripts[""] ?: "Latn"
            if (script !in HandFont.coveredScripts) {
                if (script !in HandFont.overrides) {
                    problems += "values$qualifier is written in $script, which the hand font does not cover. " +
                        "Add an override font for $script to HandFont.overrides and name it in docs/ASSETS.md."
                }
                continue
            }
            val missing = sortedMapOf<Int, MutableSet<String>>()
            for (file in group) {
                for ((name, text) in file.strings) {
                    text.codePoints().filter { !it.isIgnorable() && it !in cmap }.forEach {
                        missing.getOrPut(it) { sortedSetOf() } += "${file.relativePath}:$name"
                    }
                }
            }
            if (missing.isNotEmpty()) {
                problems += "values$qualifier uses characters missing from hand_regular.ttf:\n" +
                    missing.entries.joinToString("\n") { (cp, where) ->
                        "  U+%04X '%s' in %s".format(cp, String(Character.toChars(cp)), where.joinToString())
                    }
            }
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    @Test
    fun `cmap reader sees the documented coverage`() {
        // docs/SPEC.md and docs/ASSETS.md, section Font
        val missing = "{}÷ĸŉŊŋſ".codePoints().toArray().toSet()
        val expected = buildSet<Int> {
            addAll(0x21..0x7E) // printable ASCII
            addAll(0xC0..0xFF) // Latin-1 letters and ×
            addAll("¡§¨©«°´·»¿".codePoints().toArray().toList())
            addAll(0x0100..0x017F) // Latin Extended-A
            addAll(0x0218..0x021B) // Ș ș Ț ț
            addAll("ȷ˚ẞ‐‑–—−‘’‚“”„…€".codePoints().toArray().toList())
            removeAll(missing)
        }
        assertEquals(emptySet<Int>(), expected - cmap)
        assertEquals("documented as missing", emptySet<Int>(), missing intersect cmap)
    }

    @Test
    fun `display text resolves escapes and drops format arguments`() {
        assertEquals("it's 5% of ", StringResourceFile.displayText("""it\'s 5%% of %1${'$'}s"""))
        assertEquals("a\nb", StringResourceFile.displayText("""a\nb"""))
    }

    /** `ui_script` per values folder qualifier. */
    private fun declaredScripts(): Map<String, String> =
        files.mapNotNull { file -> file.strings["ui_script"]?.let { file.qualifier to it.trim() } }.toMap()

    private fun Int.isIgnorable(): Boolean =
        Character.isISOControl(this) || Character.getType(this) == Character.FORMAT.toInt()
}

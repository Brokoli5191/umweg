package app.brokoli5191.umweg.core.design.text

import app.brokoli5191.umweg.core.design.font.StringResourceFile
import app.brokoli5191.umweg.core.design.repoRoot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A paragraph runs in the direction of its first letter that has one, in the app as in its
 * notifications (docs/TRANSLATING.md, item 5). A left-to-right string that starts with an
 * argument text fills (`%1$s`: a name, or a value formatted in a right-to-left language the app
 * has no strings for) would run right to left whenever that text is right to left, so it starts
 * with a left-to-right mark, U+200E, in every language. A number (`%1$d`) has no letter, not
 * even in Arabic-Indic digits, and leaves the direction to the words after it; a string with no
 * letter besides its arguments has no direction of its own to keep.
 */
class LeftToRightMarkTest {
    @Test
    fun `a string that starts with a text argument and runs left to right begins with a left-to-right mark`() {
        val files = StringResourceFile.findAll(repoRoot)
        assertTrue("no translation found under ${repoRoot.path}", files.any { it.qualifier.isNotEmpty() })
        val unmarked = files.flatMap { file -> file.texts.filterValues(::needsMark).keys.map { "${file.relativePath}: $it" } }
        assertEquals("strings that start with a text argument and run left to right, without U+200E in front", emptyList<String>(), unmarked)
    }

    @Test
    fun `only a text argument in front of left-to-right words asks for the mark`() {
        assertTrue(needsMark("%1\$s · %2\$s to go"))
        assertFalse("marked", needsMark("‎%1\$s · %2\$s to go"))
        assertFalse("a number has no letter", needsMark("%1\$d of %2\$d places passed"))
        assertFalse("only an argument", needsMark("%1\$s"))
        assertFalse("no letter of its own", needsMark("%1\$s · %2\$s"))
        assertFalse("a word in front", needsMark("Open %1\$s"))
        assertTrue("German", needsMark("%1\$s (%2\$d) öffnen"))
    }

    private fun needsMark(text: String): Boolean {
        val start = text.trimStart()
        val argument = StringResourceFile.leadingFormatArgument(start) ?: return false
        return argument.last() in "sS" && firstStrongDirection(StringResourceFile.withoutFormatArguments(start)) == Character.DIRECTIONALITY_LEFT_TO_RIGHT
    }

    /** The direction of the first letter that has one, as the bidi algorithm finds a paragraph's, or null for none. */
    private fun firstStrongDirection(text: String): Byte? = text.codePoints().toArray().asSequence()
        .map(Character::getDirectionality)
        .firstOrNull { it in STRONG }
        ?.let { if (it == Character.DIRECTIONALITY_LEFT_TO_RIGHT) it else Character.DIRECTIONALITY_RIGHT_TO_LEFT }

    private companion object {
        val STRONG = setOf(
            Character.DIRECTIONALITY_LEFT_TO_RIGHT,
            Character.DIRECTIONALITY_RIGHT_TO_LEFT,
            Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC,
        )
    }
}

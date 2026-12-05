package app.brokoli5191.umweg.core.design.text

import org.junit.Assert.assertEquals
import org.junit.Test

class UnbreakableTest {
    @Test
    fun aShortNameStaysWhole() {
        assertEquals("CC BY‑SA 4.0", "CC BY-SA 4.0".unbreakable())
        assertEquals("CC0 1.0", "CC0 1.0".unbreakable())
        assertEquals("GPL‑3.0", "GPL-3.0".unbreakable())
        assertEquals("ODbL 1.0", "ODbL 1.0".unbreakable())
    }

    @Test
    fun theLimitIsInclusive() {
        val name = "Aaaaaaaa Bbbbbbb"
        assertEquals(UNBREAKABLE_WHOLE_LIMIT, name.length)
        assertEquals(name.replace(' ', ' '), name.unbreakable())
    }

    @Test
    fun aLongNameJoinsOnlyItsLastWordToTheOneBefore() {
        assertEquals("SIL Open Font License 1.1", "SIL Open Font License 1.1".unbreakable())
    }

    @Test
    fun aLongNameKeepsItsHyphensTogether() {
        assertEquals(
            "Creative Commons Attribution‑ShareAlike 4.0",
            "Creative Commons Attribution-ShareAlike 4.0".unbreakable(),
        )
    }

    @Test
    fun aLongNameWithoutASpaceIsLeftAlone() {
        assertEquals("Open‑Government‑License‑Austria", "Open-Government-License-Austria".unbreakable())
    }
}

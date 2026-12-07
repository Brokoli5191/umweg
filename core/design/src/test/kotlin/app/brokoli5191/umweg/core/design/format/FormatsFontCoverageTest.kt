package app.brokoli5191.umweg.core.design.format

import app.brokoli5191.umweg.core.design.font.TrueTypeCmap
import app.brokoli5191.umweg.core.design.repoRoot
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.util.Locale
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * What the formatters write (times, distances, durations) is drawn in the hand font, so every
 * character of it must be in the font: ICU puts U+202F before "PM" from Android 14 on, which the
 * font lacks (the way FontCoverageTest checks the string resources).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FormatsFontCoverageTest {
    private val cmap = TrueTypeCmap.read(repoRoot.resolve("design/font/hand_regular.ttf"))
    private val locales = listOf("en-US", "en-GB", "de-AT", "de-DE").map(Locale::forLanguageTag)
    private val noon = ZonedDateTime.of(2026, 6, 1, 14, 35, 0, 0, ZoneOffset.UTC)

    private fun samples(locale: Locale): List<String> {
        val units = UnitSystem.of(locale)
        val distances = listOf(7.2, 120.0, 300.0, 851.0, 996.0, 3_412.0, 12_345.0).map { Formats.distance(it, locale, units) }
        val durations = listOf(20.0, 41 * 60.0, 60 * 60.0, 65 * 60.0, 125 * 60.0).map { Formats.duration(it, locale) }
        val times = listOf(true, false).flatMap { is24 ->
            listOf(noon, noon.withHour(9), noon.withHour(0)).map {
                Formats.timeOfDay(it.toInstant().toEpochMilli(), locale, is24, ZoneOffset.UTC)
            }
        }
        return distances + durations + times
    }

    @Test
    fun everyCharacterTheFormattersWriteIsInTheHandFont() {
        val missing = sortedMapOf<Int, MutableSet<String>>()
        for (locale in locales) {
            for (text in samples(locale)) {
                text.codePoints().filter { it !in cmap }.forEach { missing.getOrPut(it) { sortedSetOf() } += "$locale: $text" }
            }
        }
        assertTrue(
            "characters missing from hand_regular.ttf:\n" + missing.entries.joinToString("\n") { (cp, where) ->
                "  U+%04X in %s".format(cp, where.take(3).joinToString())
            },
            missing.isEmpty(),
        )
    }

    @Test
    fun noSpaceIsLeftThatALineCouldEndAt() {
        for (locale in locales) {
            for (text in samples(locale)) {
                assertTrue("'$text' ($locale) has a breaking space", text.none { it == ' ' || it == ' ' || it == ' ' })
            }
        }
    }
}

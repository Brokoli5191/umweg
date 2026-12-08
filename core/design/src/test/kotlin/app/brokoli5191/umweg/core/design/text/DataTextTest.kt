package app.brokoli5191.umweg.core.design.text

import android.content.Context
import android.graphics.Paint
import android.graphics.text.TextRunShaper
import android.icu.text.BreakIterator
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.em
import androidx.core.content.res.ResourcesCompat
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.umweg.core.design.R
import app.brokoli5191.umweg.core.design.font.HandCoverage
import app.brokoli5191.umweg.core.design.font.HandFont
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Which runs of a text the fallback font draws, at its own size ([fallbackRuns]), and that the
 * text stack draws every cluster from another font inside such a run. Grapheme clusters come from
 * Android's ICU, hence Robolectric. Names in these texts are made up.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class DataTextTest {
    /** Like the hand font: printable ASCII but the braces, a few more Latin letters and signs, no combining marks. */
    private val coverage = HandCoverage((0x20..0x7E).filter { it != '{'.code && it != '}'.code } + "äöüßéÄÖÜ°©€".codePoints().toArray().toList())

    private fun runs(text: String, cover: HandCoverage = coverage): List<String> = fallbackRuns(text, cover).map { text.substring(it.start, it.end) }

    @Test
    fun aTextTheHandFontDrawsHasNoRun() {
        assertEquals(emptyList<String>(), runs("Größe am Kelmarin-Ufer: 3 €, 12 °C."))
        assertEquals(emptyList<String>(), runs(""))
    }

    @Test
    fun hebrewWordsAndTheSpaceBetweenThemAreOneRun() {
        assertEquals(listOf("שלום עולם"), runs("שלום עולם"))
    }

    @Test
    fun aHebrewNameInALatinSentenceIsARunWithTheCommaAfterIt() {
        assertEquals(listOf("בית שלום,"), runs("Hier stand בית שלום, erbaut 1900."))
        assertEquals(listOf(11..19), fallbackRuns("Hier stand בית שלום, erbaut 1900.", coverage).map { it.start..it.end - 1 })
    }

    @Test
    fun digitsBetweenHebrewWordsGoWithThem() {
        assertEquals(listOf("בשנת 1900 נבנה הבית."), runs("בשנת 1900 נבנה הבית."))
    }

    @Test
    fun thaiWithItsMarksAndTheNumberAfterItIsOneRun() {
        assertEquals(listOf("สวนสาธารณะ ซอย 3"), runs("สวนสาธารณะ ซอย 3"))
    }

    @Test
    fun aGreekStreetTakesItsNumberAndPunctuation() {
        assertEquals(listOf("Οδός Κελμαρίνης-Βάλτου, 12..."), runs("Οδός Κελμαρίνης-Βάλτου, 12..."))
        // Bullets the hand font lacks do not cut the digits off from the Greek around them.
        assertEquals(listOf("Πλατεία • 12 • Κελμαρίνη"), runs("Πλατεία • 12 • Κελμαρίνη"))
    }

    @Test
    fun anAccentTheHandFontLacksTakesItsLetterAlong() {
        assertEquals(listOf("é", "é"), runs("Café Vélo"))
        val withTheMark = HandCoverage((0x20..0x7E) + 0x301)
        assertEquals(emptyList<String>(), runs("Café Vélo", withTheMark))
    }

    @Test
    fun anEmojiIsARunAndTheFullStopAfterItGoesWithIt() {
        assertEquals(listOf("☕", "🌳."), runs("Café ☕ am Bach 🌳."))
        assertEquals(listOf("👨‍👩‍👧"), runs("👨‍👩‍👧 Familie"))
        assertEquals(listOf("1️⃣"), runs("1️⃣ Kelmarin"))
    }

    @Test
    fun aTextStyleSelectorLeavesItsBaseToTheHandFont() {
        assertEquals(emptyList<String>(), runs("©︎"))
        assertEquals(listOf("©️"), runs("©️"))
    }

    @Test
    fun controlAndFormatCharactersDrawNothing() {
        // Bidi marks around and between Hebrew words go with them.
        assertEquals(listOf("‏שלום‏ עולם"), runs("‏שלום‏ עולם"))
        // A joiner, a zero-width space or a soft hyphen in a Latin word asks for no other font.
        assertEquals(emptyList<String>(), runs("Kel‍mar​in­hof"))
    }

    @Test
    fun digitsBesideASignTheHandFontLacksKeepItsSize() {
        assertEquals(listOf("′", "″"), runs("48°12′30″ N"))
        assertEquals(listOf("№", "{", "}"), runs("Ufer № 5 {Nord}"))
        assertEquals(listOf("½,", "£"), runs("Kelmarin Hof 12½, £3 Eintritt"))
    }

    @Test
    fun aParagraphEndsWhatItsLettersReach() {
        assertEquals(listOf("שלום"), runs("שלום\n12"))
        assertEquals(listOf("שלום", "עולם"), runs("שלום\r\n12 עולם"))
    }

    @Test
    fun theSizeIsASpanAndTheTextAndItsOtherSpansStay() {
        val language = SpanStyle(localeList = LocaleList("he"))
        val text = buildAnnotatedString { withStyle(language) { append("Kelmarin שלום") } }
        val sized = fallbackSized(text, coverage, 0.5f)
        assertEquals(text.text, sized.text)
        assertEquals(
            listOf(AnnotatedString.Range(language, 0, 13), AnnotatedString.Range(SpanStyle(fontSize = 0.5.em), 9, 13)),
            sized.spanStyles,
        )
        // Nothing to do: the very same text.
        val latin = AnnotatedString("Kelmarin")
        assertSame(latin, fallbackSized(latin, coverage, 0.5f))
    }

    @Test
    fun unknownCoverageAddsNoSpan() {
        val text = AnnotatedString("שלום")
        assertSame(text, fallbackSized(text, coverage = null, scale = 0.5f))
    }

    @Test
    fun onlyTheHandFontsStylesSetTheFallbackSmaller() {
        assertEquals(1f / HandFont.SIZE_SCALE, TextStyle(fontFamily = HandFont.family).fallbackScale()!!, 0f)
        assertNull(TextStyle(fontFamily = FontFamily.SansSerif).fallbackScale())
        assertNull(TextStyle().fallbackScale())
    }

    /**
     * What the rule says against what the text stack does: each cluster of these texts whose
     * glyph comes from a font other than the hand font lies in a run. (Clusters the hand font
     * draws may lie in one too: the digits and spaces between Hebrew words.)
     */
    @Test
    fun everyClusterAnotherFontDrawsIsInARun() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val paint = Paint().apply {
            typeface = ResourcesCompat.getFont(context, R.font.hand_regular)
            textSize = 40f
        }
        val handCoverage = HandFont.coverage(context.resources)!!
        val texts = listOf(
            "Hier stand בית שלום, erbaut 1900.",
            "בשנת 1900 נבנה הבית.",
            "‏שלום‏ עולם",
            "שלום 5 ₪",
            "Οδός Κελμαρίνης-Βάλτου, 12...",
            "Πλατεία • 12 • Κελμαρίνη",
            // Punctuation after a Greek letter: which of it Roboto draws on.
            "Α!Α,Α-Α.Α:Α;Α?Α‐Α‑Α\"Α'Α(Α)Α/Α&Α+Α*Α#Α%Α@Α€Α1Α Α Α–Α—Α…Α«Α",
            "ש!ש,ש-ש.ש:ש;ש?ש‐ש‑ש\"ש",
            "สวนสาธารณะ ซอย 3",
            "पुराना कुआँ, बाग़.",
            "Vườn Ổi, ngõ 3",
            "Café Vélo",
            "Café ☕ am Brunnen 🌳.",
            "👨‍👩‍👧 Familie",
            "1️⃣ Kelmarin",
            "©️ ©︎",
            "花园小路 12号",
            "حديقة الورد.",
            "Kelmarin Hof 12½, £3 Eintritt",
            "Brunnen • Linde • Weg ← 200 m",
            "Ufer № 5 {Nord} ± 2 km²",
            "48°12′30″ N, 16°22′ O",
            "Halle™ Saal® ‰ ¥ ₹ ₽ $ €",
            // Spaces, marks and isolates the hand font lacks, and the punctuation after them.
            "Bienvenue\u202F! Oui\u202F? Non\u202F: a\u202F; b",
            "Kelmarin\u00A0! 12\u00A0km",
            "12\u2009345 m, 5\u2007km, a\u200Ab, c\u2002d, e\u3000f",
            "\u2068שלום\u2069, 5 km",
            "שלום\u200F, 5 km",
            "שלום\u00A0, 5 km",
            "Οδός\u202F: 5",
            "\u200E12\u200E km \u2066Kelmarin\u2069 \u2067שלום\u2069.",
            "Kel\u200Dmar\u200Bin\u00ADhof\u2060. Ufer\u200B! Weg\u200C, Hof\u2060? Platz\u00AD: Tor\uFEFF; Bach\u034F.",
        )
        val outside = mutableListOf<String>()
        for (text in texts) {
            val runs = fallbackRuns(text, handCoverage)
            val clusters = BreakIterator.getCharacterInstance()
            clusters.setText(text)
            var start = clusters.first()
            var end = clusters.next()
            var glyphs = 0
            while (end != BreakIterator.DONE) {
                // The text up to this cluster's end, shaped in its context: the glyphs it adds are the cluster's.
                val shaped = TextRunShaper.shapeTextRun(text, 0, end, 0, text.length, 0f, 0f, false, paint)
                val count = shaped.glyphCount()
                // The hand font is read from the app's resources; the system's fonts are files.
                val other = count > glyphs && shaped.getFont(count - 1).file != null
                if (other && runs.none { start >= it.start && end <= it.end }) {
                    outside += "\"${text.substring(start, end)}\" in \"$text\" (${shaped.getFont(count - 1).file?.name})"
                }
                glyphs = count
                start = end
                end = clusters.next()
            }
        }
        assertEquals("clusters another font draws, outside every run", emptyList<String>(), outside)
    }
}

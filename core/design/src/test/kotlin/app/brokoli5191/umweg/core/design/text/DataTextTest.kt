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
import androidx.compose.ui.unit.sp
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
    /**
     * Like the hand font: printable ASCII but the braces, a few more Latin letters and signs, a
     * no-break space, the quotation marks but the single guillemets, no combining marks.
     */
    private val coverage = HandCoverage((0x20..0x7E).filter { it != '{'.code && it != '}'.code } + "äöüßéÄÖÜ°©€\u00A0„“”‚‘’«»".codePoints().toArray().toList())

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
    fun anEmojiIsARunAndTheFullStopAfterItIsTheHandFonts() {
        assertEquals(listOf("☕", "🌳"), runs("Café ☕ am Bach 🌳."))
        assertEquals(listOf("👨‍👩‍👧"), runs("👨‍👩‍👧 Familie"))
        assertEquals(listOf("1️⃣"), runs("1️⃣ Kelmarin"))
    }

    @Test
    fun aTextStyleSelectorLeavesItsBaseToTheHandFont() {
        assertEquals(emptyList<String>(), runs("©︎"))
        assertEquals(listOf("©️"), runs("©️"))
    }

    @Test
    fun bidiMarksIsolatesAndJoinersAskForNoFont() {
        // Bidi marks around and between Hebrew words go with them.
        assertEquals(listOf("\u200Fשלום\u200F עולם"), runs("\u200Fשלום\u200F עולם"))
        // A joiner, a soft hyphen or a word joiner in a Latin word asks for no other font, nor do
        // left-to-right marks and isolates around Latin words and numbers.
        assertEquals(emptyList<String>(), runs("Kel\u200Dmar\u00ADin\u2060hof, Ufer\u200C!"))
        assertEquals(emptyList<String>(), runs("\u2068Kelmarin\u2069 \u200E12\u200E km, \u2066Ufer\u2069. Hof\u2060?"))
        // After a bidi mark or an isolate the text stack chooses the font afresh: the comma is the
        // hand font's. After a soft hyphen it draws on in the font before it: the comma is Roboto's.
        assertEquals(listOf("Οδός"), runs("Οδός\u200E, 5 km"))
        assertEquals(listOf("\u2067Οδός"), runs("\u2067Οδός\u2069, 5 km"))
        assertEquals(listOf("Οδός\u00AD,"), runs("Οδός\u00AD, 5 km"))
    }

    @Test
    fun aSpaceTheHandFontLacksIsTheFallbacksAndThePunctuationAfterItTheHandFonts() {
        // A narrow no-break space before French punctuation, a thin space between thousands.
        assertEquals(listOf("\u202F", "\u202F"), runs("Bienvenue\u202F! Oui\u202F?"))
        assertEquals(listOf("\u2009"), runs("12\u2009345 m"))
        assertEquals(listOf("\u2009"), runs("Oui\u2009!"))
        // A zero-width space and a tab are the system's sans's.
        assertEquals(listOf("\u200B"), runs("Ufer\u200B! Hof"))
        assertEquals(listOf("\t", "\t"), runs("Kelmarin\t5, Hof\t!"))
        // The hand font's no-break space is its own, but after a Hebrew word it goes with the word.
        assertEquals(emptyList<String>(), runs("Kelmarin\u00A0! 12\u00A0km"))
        assertEquals(listOf("שלום\u00A0,"), runs("שלום\u00A0, 5 km"))
    }

    @Test
    fun digitsBesideASignTheHandFontLacksKeepItsSize() {
        assertEquals(listOf("′", "″"), runs("48°12′30″ N"))
        assertEquals(listOf("№", "{", "}"), runs("Ufer № 5 {Nord}"))
        assertEquals(listOf("½", "£"), runs("Kelmarin Hof 12½, £3 Eintritt"))
    }

    @Test
    fun aParagraphEndsWhatItsLettersReach() {
        assertEquals(listOf("שלום"), runs("שלום\n12"))
        assertEquals(listOf("שלום", "עולם"), runs("שלום\r\n12 עולם"))
    }

    @Test
    fun bothMarksOfAPairTakeTheSizeOfWhatTheyEnclose() {
        // At the paragraph's end the closing mark went with the Greek, the opening one stayed.
        assertEquals(listOf("(Κελμαρίνη)"), runs("Kelmarin (Κελμαρίνη)"))
        assertEquals(listOf("(Κελμαρίνη)"), runs("Kelmarin (Κελμαρίνη) Ufer"))
        assertEquals(listOf("(Κελμαρίνη)"), runs("(Κελμαρίνη) Ufer"))
        assertEquals(listOf("(בית כנסת)."), runs("Synagoge (בית כנסת)."))
        assertEquals(listOf("(สวนสาธารณะ)"), runs("Park (สวนสาธารณะ)"))
        // What the pair encloses goes with it: the number after the Greek, the inner quotation marks.
        assertEquals(listOf("(Οδός Κελμαρίνης 12)"), runs("Kelmarin (Οδός Κελμαρίνης 12) Ufer"))
        assertEquals(listOf("(„Κελμαρίνη“)"), runs("Kelmarin („Κελμαρίνη“)"))
    }

    @Test
    fun quotationMarksPairAsLanguagesWriteThem() {
        assertEquals(listOf("„Κελμαρίνη“"), runs("Kelmarin „Κελμαρίνη“"))
        assertEquals(listOf("“Κελμαρίνη”"), runs("Kelmarin “Κελμαρίνη”"))
        assertEquals(listOf("„Κελμαρίνη”"), runs("Kelmarin „Κελμαρίνη”"))
        assertEquals(listOf("”Κελμαρίνη”"), runs("Kelmarin ”Κελμαρίνη”"))
        assertEquals(listOf("«Κελμαρίνη»"), runs("«Κελμαρίνη», Ufer"))
        assertEquals(listOf("»Κελμαρίνη«"), runs("»Κελμαρίνη« am Ufer"))
        assertEquals(listOf("\"שלום\""), runs("\"שלום\" Kelmarin"))
        assertEquals(listOf("'שלום'"), runs("Kelmarin 'שלום'"))
        // An apostrophe pairs with nothing: the quotation marks pair.
        assertEquals(listOf("‘Κελμαρίνη’"), runs("L’Ufer’s ‘Κελμαρίνη’"))
    }

    @Test
    fun aPairAroundTheHandFontsLettersIsTheHandFonts() {
        // Words in two scripts: both brackets, and the full stop after them, at the hand font's size.
        assertEquals(listOf("בית כנסת"), runs("Synagoge (Kelmarin בית כנסת)."))
        assertEquals(listOf("שלום"), runs("„שלום Kelmarin“"))
        assertEquals(listOf("שלום"), runs("Ufer (12) שלום"))
        // Marks the hand font lacks are the fallback's, whatever they enclose.
        assertEquals(listOf("{", "}"), runs("Ufer {Nord}"))
        assertEquals(listOf("‹", "›"), runs("‹Kelmarin›"))
        // Unpaired marks stay as they were.
        assertEquals(listOf("Κελμαρίνη)"), runs("Kelmarin Κελμαρίνη)"))
    }

    @Test
    fun afterAPairOfTheHandFontsOnlyThePunctuationOnItGoesBackToItsSize() {
        // The full stop or comma the text stack draws on in the closing bracket's font goes with it; the number after that,
        // between a Greek name and a Greek word, still goes with them.
        assertEquals(listOf("Κελμαρίνη", " 12 Βάλτου"), runs("(Kelmarin Κελμαρίνη) 12 Βάλτου"))
        assertEquals(listOf("Κελμαρίνη", " 12 Βάλτου"), runs("(Kelmarin Κελμαρίνη), 12 Βάλτου"))
        assertEquals(listOf("בית כנסת"), runs("Synagoge (Kelmarin בית כנסת)."))
        // "(Engl. Kelmarin, Kelmarin) of 1482", in Russian.
        assertEquals(listOf("англ.", "Кельмарин", " 1482 года"), runs("(англ. Kelmarin, Кельмарин) 1482 года"))
    }

    @Test
    fun theSizeIsASpanAndTheTextAndItsOtherSpansStay() {
        val language = SpanStyle(localeList = LocaleList("he"))
        val text = buildAnnotatedString { withStyle(language) { append("Kelmarin שלום") } }
        val sized = fallbackSized(text, coverage, 16.sp)
        assertEquals(text.text, sized.text)
        assertEquals(
            listOf(AnnotatedString.Range(language, 0, 13), AnnotatedString.Range(SpanStyle(fontSize = 16.sp), 9, 13)),
            sized.spanStyles,
        )
        // Nothing to do: the very same text.
        val latin = AnnotatedString("Kelmarin")
        assertSame(latin, fallbackSized(latin, coverage, 16.sp))
    }

    @Test
    fun underASizeOfItsOwnARunTakesItsShare() {
        val own = SpanStyle(fontSize = 30.sp)
        val text = buildAnnotatedString {
            append("שלום Kelmarin ")
            withStyle(own) { append("עולם") }
        }
        assertEquals(
            listOf(AnnotatedString.Range(own, 14, 18), AnnotatedString.Range(SpanStyle(fontSize = 16.sp), 0, 4), AnnotatedString.Range(SpanStyle(fontSize = (1f / HandFont.SIZE_SCALE).em), 14, 18)),
            fallbackSized(text, coverage, 16.sp).spanStyles,
        )
    }

    @Test
    fun unknownCoverageAddsNoSpan() {
        val text = AnnotatedString("שלום")
        assertSame(text, fallbackSized(text, coverage = null, size = 16.sp))
    }

    @Test
    fun theFallbackIsSetAtMaterialsSizeInSp() {
        // Material's sizes, which the system enlarges at a larger font scale as it enlarges Material's text.
        assertEquals(16f, TextStyle(fontFamily = HandFont.family, fontSize = (16f * HandFont.SIZE_SCALE).sp).fallbackSize()!!.value, 0.001f)
        assertTrue(TextStyle(fontFamily = HandFont.family, fontSize = (16f * HandFont.SIZE_SCALE).sp).fallbackSize()!!.isSp)
        assertEquals(13f, TextStyle(fontFamily = HandFont.family, fontSize = (13f * HandFont.SIZE_SCALE).sp).fallbackSize()!!.value, 0.001f)
        // A size not given in sp: the same share of whatever size the text is set at.
        assertEquals((1f / HandFont.SIZE_SCALE).em, TextStyle(fontFamily = HandFont.family).fallbackSize())
        assertEquals((1f / HandFont.SIZE_SCALE).em, TextStyle(fontFamily = HandFont.family, fontSize = 1.2.em).fallbackSize())
        // Not the hand font: Material's sizes already.
        assertNull(TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 16.sp).fallbackSize())
        assertNull(TextStyle().fallbackSize())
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
            "Οδός\u200E, 5 km",
            "\u2067Οδός\u2069, 5 km",
            "a\u2061b\u2062c\u2063d\u2064e! Kelmarin\t5, Hof\t!",
            "Oui\u2009! Οδός\u00AD, 5 km",
            // Brackets and quotation marks around another script, and around two.
            "Kelmarin (Κελμαρίνη), Ufer (בית כנסת). Synagoge (Kelmarin בית כנסת).",
            "Kelmarin „Κελμαρίνη“, «שלום» und \"שלום\": ‹Κελμαρίνη›!",
        )
        val outside = mutableListOf<String>()
        val clusters = BreakIterator.getCharacterInstance()
        for (text in texts) {
            val runs = fallbackRuns(text, handCoverage)
            clusters.setText(text)
            // With the size spans, the text stack lays out each run, and each stretch between two, on
            // its own, choosing its fonts afresh: so it is shaped here.
            val edges = (listOf(0, text.length) + runs.flatMap { listOf(it.start, it.end) }).distinct().sorted()
            for ((pieceStart, pieceEnd) in edges.zipWithNext()) {
                var start = pieceStart
                var glyphs = 0
                while (start < pieceEnd) {
                    val end = clusters.following(start)
                    // The piece up to this cluster's end: the glyphs it adds are the cluster's.
                    val shaped = TextRunShaper.shapeTextRun(text, pieceStart, end - pieceStart, pieceStart, pieceEnd - pieceStart, 0f, 0f, false, paint)
                    val count = shaped.glyphCount()
                    // The hand font is read from the app's resources; the system's fonts are files.
                    val other = count > glyphs && shaped.getFont(count - 1).file != null
                    if (other && runs.none { start >= it.start && end <= it.end }) {
                        outside += "\"${text.substring(start, end)}\" in \"$text\" (${shaped.getFont(count - 1).file?.name})"
                    }
                    glyphs = count
                    start = end
                }
            }
        }
        assertEquals("clusters another font draws, outside every run", emptyList<String>(), outside)
    }
}

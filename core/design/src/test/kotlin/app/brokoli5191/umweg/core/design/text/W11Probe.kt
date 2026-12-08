package app.brokoli5191.umweg.core.design.text

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.text.TextRunShaper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.core.content.res.ResourcesCompat
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.umweg.core.design.R
import app.brokoli5191.umweg.core.design.TextMarks
import app.brokoli5191.umweg.core.design.font.HandFont
import app.brokoli5191.umweg.core.design.theme.HAND_TITLE_LINE_HEIGHT
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import java.io.File
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Not for the repository: what the text stack draws from which font, and title ink at the smaller size. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "en-w400dp-h2400dp-xhdpi")
class W11Probe {
    @get:Rule
    val compose = createComposeRule()

    private val out = System.getenv("UMWEG_W11_PROBE")?.let(::File)
    private val context get() = ApplicationProvider.getApplicationContext<Context>()

    private val corpus = listOf(
        "Latin only, 1900.",
        "שלום עולם",
        "בשנת 1900 נהרס.",
        "תרצ\"ט.",
        "Hier stand בית שלום, erbaut 1900.",
        "Ελληνικά-Ρόδος, 12.",
        "Οδός Κελμαρίνης 12",
        "Α!Α,Α-Α.Α:Α;Α?Α‐Α‑Α\"Α'Α(Α)Α/Α&Α+Α*Α#Α%Α@Α€Α1Α Α Α–Α—Α…Α«Α",
        "ש!ש,ש-ש.ש:ש;ש?ש‐ש‑ש\"ש",
        "ถนนสุขุมวิท ซอย 3",
        "दिल्ली, भारत.",
        "Việt Nam ế",
        "Café Vélo",
        "Café ☕ am Brunnen 🌳.",
        "👨‍👩‍👧 Familie",
        "‏שלום‏ עולם",
        "花园小路 12号",
        "مرحبا بالعالم.",
        "a {b} ¢ £",
        "©️ ©︎",
        "Cafe\u0301 Ve\u0301lo",
        "Kel\u00ADmarin",
        "Kelmarin Hof 12½, £3 Eintritt",
        "Brunnen • Linde • Weg ← 200 m",
        "Ufer № 5 {Nord} ± 2 km²",
        "48°12′30″ N, 16°22′ O",
        "Halle™ Saal® ‰ ¥ ₹ ₽ $ €",
        "Ελλάδα • 12 • Κελμαρίνη",
        "שלום 5 ₪",
        "1️⃣ Kelmarin",
        "Οδός Κελμαρίνης-Βάλτου, 12...",
    )

    private fun fontName(font: android.graphics.fonts.Font): String = font.file?.name?.substringBefore('.') ?: "HAND"

    @Test
    fun itemization() {
        assumeTrue(out != null)
        val hand = ResourcesCompat.getFont(context, R.font.hand_regular)!!
        val paint = Paint().apply { typeface = hand; textSize = 40f }
        val coverage = HandFont.coverage(context.resources)!!
        val report = StringBuilder()
        for (text in corpus) {
            val it = android.icu.text.BreakIterator.getCharacterInstance()
            it.setText(text)
            var s = it.first()
            var e = it.next()
            var last = 0
            val line = StringBuilder()
            val runs = fallbackRuns(text, coverage)
            val notes = StringBuilder()
            while (e != android.icu.text.BreakIterator.DONE) {
                val g = TextRunShaper.shapeTextRun(text, 0, e, 0, text.length, 0f, 0f, false, paint)
                val font = if (g.glyphCount() > last) fontName(g.getFont(g.glyphCount() - 1)) else "-"
                last = g.glyphCount()
                val cluster = text.substring(s, e).codePoints().toArray().joinToString("+") { "%04X".format(it) }
                val inRun = runs.any { r -> s >= r.start && e <= r.end }
                line.append("[$cluster:$font${if (inRun) "*" else ""}] ")
                if (font != "HAND" && font != "-" && !inRun) notes.append(" OTHER-FONT-OUTSIDE-RUN($cluster)")
                s = e
                e = it.next()
            }
            report.appendLine("$text\n   $line\n   runs: ${runs.joinToString { "${it.start}-${it.end}" }}$notes")
        }
        out!!.mkdirs()
        File(out, "itemization3.txt").writeText(report.toString())
    }

    private val label = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 11.sp)

    private val titleSamples = listOf(
        "hand ĥĝ ŝĵ" to "ĥĝ ŝĵ ĥĝ",
        "thai" to "ปิ่น ฝั่ง ฟื้น ฎุ ฏู ญู ฤๅ",
        "devanagari" to "किं कीं कैं कँ कृ कु कू ह्र द्ध श्री ज्ञ",
        "vietnamese" to "ẫ ẩ ẵ ẳ ậ ệ ộ ặ ỡ ữ",
        "hebrew" to "שָׁלוֹם בְּרֵאשִׁית ךןףץק",
        "arabic" to "مرحبا بالعالم ججج",
        "cjk" to "花园小路 東京",
        "latin stack" to "ǻ ḗ ṓ ǖ ǘ ṻ",
        "greek" to "ἄλφα ὦ ΐ ΰ",
        "tibetan" to "བསྒྲུབས་ བཀྲ་ཤིས་ ཧཱུྃ",
        "myanmar" to "မြန်မာ သင်္ချိုင်း ကြွေ့",
        "khmer" to "ស្ត្រី ក្បាល ព្រះ",
        "lao" to "ເຂົ້າ ພາສາລາວ ຫຼວງ",
        "bengali" to "বাংলা ক্ষ্ম্য ঙ্ক্ষ",
        "kannada" to "ಕನ್ನಡ ಸ್ತ್ರೀ ಕ್ಷ್ಮ",
        "malayalam" to "മലയാളം ക്ഷ്മ സ്ത്രീ",
        "sinhala" to "සිංහල ශ්\u200dරී ක්‍ෂ",
        "telugu" to "తెలుగు స్త్రీ క్ష్మ",
        "tamil" to "தமிழ் ஸ்ரீ கொ",
        "oriya" to "ଓଡ଼ିଆ ସ୍ତ୍ରୀ",
        "gujarati" to "ગુજરાતી સ્ત્રી",
        "gurmukhi" to "ਪੰਜਾਬੀ ਸ੍ਰੀ ਖ਼ੁ",
        "ethiopic" to "አዲስ ቈ ፘ",
    )

    private fun titleInk(name: String) {
        assumeTrue(out != null)
        val layouts = HashMap<Int, TextLayoutResult>()
        val bounds = HashMap<Int, Rect>()
        var sizePx = 0f
        compose.setContent {
            UmwegTheme {
                val tight = MaterialTheme.typography.headlineSmall
                sizePx = with(LocalDensity.current) { tight.fontSize.toPx() }
                Column(Modifier.background(UmwegTheme.colors.paper).width(400.dp)) {
                    titleSamples.forEachIndexed { i, (_, text) ->
                        for (smaller in listOf(true, false)) {
                            val key = 2 * i + if (smaller) 0 else 1
                            Box(Modifier.padding(vertical = 32.dp)) {
                                Text(
                                    if (smaller) rememberDataText(text, tight) else AnnotatedString(text),
                                    Modifier.onGloballyPositioned { bounds[key] = it.boundsInRoot() },
                                    style = tight,
                                    softWrap = false,
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Visible,
                                    onTextLayout = { layouts[key] = it },
                                )
                            }
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
        val pad = with(androidx.compose.ui.unit.Density(2f)) { 32.dp.toPx() }
        val report = StringBuilder("font size ${"%.1f".format(sizePx)} px; tight pitch ${"%.1f".format(sizePx * HAND_TITLE_LINE_HEIGHT)} px (${HAND_TITLE_LINE_HEIGHT} em)\n")
        report.appendLine("ink above / below the baseline, em of the title size: smaller runs (W11) | hand size (1.1.0)")
        val worst = Array(2) { FloatArray(2) }
        var handTop = 0f
        var handBottom = 0f
        titleSamples.forEachIndexed { i, (label, _) ->
            val cells = (0..1).map { variant ->
                val key = 2 * i + variant
                val box = bounds.getValue(key)
                val area = Rect(box.left, box.top - pad, box.right, box.bottom + pad)
                val lines = TextMarks(bitmap, area).lines
                val baseline = pad + layouts.getValue(key).firstBaseline
                val top = (baseline - lines.first().first) / sizePx
                val bottom = (lines.last().last + 1 - baseline) / sizePx
                if (i == 0) {
                    handTop = top
                    handBottom = bottom
                } else {
                    worst[variant][0] = maxOf(worst[variant][0], top)
                    worst[variant][1] = maxOf(worst[variant][1], bottom)
                }
                "%.3f / %.3f".format(top, bottom)
            }
            report.appendLine("%-12s %s | %s".format(label, cells[0], cells[1]))
        }
        report.appendLine("hand font alone: %.3f + %.3f = %.3f em".format(handTop, handBottom, handTop + handBottom))
        for ((variant, what) in listOf(0 to "smaller runs", 1 to "hand size")) {
            val (top, bottom) = worst[variant][0] to worst[variant][1]
            report.appendLine("%s, other scripts: highest %.3f, lowest %.3f; worst pair %.3f em against the pitch %.3f".format(what, top, bottom, maxOf(top, handTop) + maxOf(bottom, handBottom), HAND_TITLE_LINE_HEIGHT))
        }
        out!!.mkdirs()
        File(out, "title-ink-$name.txt").writeText(report.toString())
        File(out, "title-ink-$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    @Config(qualifiers = "en-w400dp-h5000dp-xhdpi")
    fun titleInkAt1() = titleInk("1.0")

    @Test
    @Config(fontScale = 2f, qualifiers = "en-w400dp-h6000dp-xhdpi")
    fun titleInkAt2() = titleInk("2.0")

    private fun titles(name: String) {
        assumeTrue(out != null)
        compose.setContent {
            UmwegTheme {
                val tight = MaterialTheme.typography.headlineSmall
                Column(Modifier.background(UmwegTheme.colors.paper).width(400.dp).padding(8.dp)) {
                    for ((label, text) in titleSamples.filter { it.first in setOf("thai", "devanagari", "vietnamese", "hebrew", "tibetan", "myanmar") }) {
                        Text("$label: tight (1.12), smaller runs", style = this@W11Probe.label)
                        Row {
                            Text(rememberDataText("$text $text", tight), Modifier.width(300.dp), style = tight)
                        }
                        Text("$label: 1.1.0 / W10 (Material line height), smaller runs", style = this@W11Probe.label)
                        Text(rememberDataText("$text $text", tight), Modifier.width(300.dp), style = tight.titleLines(covered = false))
                    }
                }
            }
        }
        compose.waitForIdle()
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        out!!.mkdirs()
        File(out, "titles-$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    @Config(qualifiers = "en-w400dp-h3000dp-xhdpi")
    fun titlesAt1() = titles("1.0")

    @Test
    @Config(fontScale = 2f, qualifiers = "en-w400dp-h4800dp-xhdpi")
    fun titlesAt2() = titles("2.0")

    private val symbolSamples = listOf(
        "Kelmarin Hof 12½, £3 Eintritt",
        "Brunnen • Linde • Weg ← 200 m",
        "Café ☕ Vinterhof 🌳 am Bach",
        "Ufer № 5 {Nord} ± 2 km²",
        "48°12′30″ N, 16°22′ O",
        "Halle™ Saal® ‰ ¥ ₹ ₽ $ €",
    )

    /** Runs without letters, marks or emoji: the symbols' own runs, for the hand-size variant. */
    private fun symbolOnly(text: String, run: androidx.compose.ui.text.TextRange): Boolean =
        text.substring(run.start, run.end).codePoints().noneMatch {
            Character.isLetter(it) || Character.getType(it).let { t -> t == Character.NON_SPACING_MARK.toInt() || t == Character.COMBINING_SPACING_MARK.toInt() } || it >= 0x1F000 || it in 0x2600..0x27BF
        }

    @Test
    @Config(qualifiers = "en-w400dp-h2000dp-xhdpi")
    fun symbols() {
        assumeTrue(out != null)
        val coverage = HandFont.coverage(context.resources)!!
        compose.setContent {
            UmwegTheme {
                val styles = listOf(
                    "bodyLarge" to MaterialTheme.typography.bodyLarge,
                    "headlineSmall" to MaterialTheme.typography.headlineSmall,
                    "labelMedium" to MaterialTheme.typography.labelMedium,
                )
                Column(Modifier.background(UmwegTheme.colors.paper).width(400.dp).padding(8.dp)) {
                    for ((name, style) in styles) {
                        for (text in symbolSamples) {
                            val shown = if (name == "headlineSmall") text.lowercase() else text
                            val runs = fallbackRuns(shown, coverage)
                            val small = fallbackSized(AnnotatedString(shown), coverage, 1f / HandFont.SIZE_SCALE)
                            val mixed = androidx.compose.ui.text.buildAnnotatedString {
                                append(shown)
                                for (run in runs) if (!symbolOnly(shown, run)) addStyle(androidx.compose.ui.text.SpanStyle(fontSize = (1f / HandFont.SIZE_SCALE).em), run.start, run.end)
                            }
                            Text("$name: symbols at the fallback's size | symbols at the hand's size", style = label)
                            Text(small, style = style)
                            Text(mixed, style = style)
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        out!!.mkdirs()
        File(out, "symbols.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}

package app.brokoli5191.umweg.core.design.font

import android.annotation.SuppressLint
import android.content.res.Resources
import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import app.brokoli5191.umweg.core.design.R
import java.io.InputStream
import java.util.BitSet

/**
 * The family all of the app's text is set in for the UI's script: titles, body text, numbers and
 * labels alike (not the few texts of [app.brokoli5191.umweg.core.design.theme.SystemSans]), and
 * whether it is the hand font itself or what stands in for it.
 */
@Immutable
data class UiFont(val family: FontFamily, val isHand: Boolean) {
    /** How much larger than Material's type scale the text is set: [HandFont.SIZE_SCALE] for the hand font. */
    val sizeScale: Float
        get() = if (isHand) HandFont.SIZE_SCALE else 1f
}

/**
 * The one place that resolves the hand font ("Umweg Hand", `design/font/hand_regular.ttf`), for
 * all of the app's text.
 *
 * The hand font covers Latin only. Each language declares the ISO 15924 script of its
 * strings in `R.string.ui_script`; a script the hand font does not cover uses its entry in
 * [overrides], or the system sans. Every override must also be named in docs/ASSETS.md.
 * `FontCoverageTest` enforces both. Text from the data (a place's name, a Wikipedia extract)
 * cannot be checked ahead: a letter the font lacks is drawn by the system's fallback font.
 */
object HandFont {
    /** ISO 15924 codes of the scripts the hand font covers. */
    val coveredScripts: Set<String> = setOf("Latn")

    /** Override families for scripts the hand font does not cover, keyed by ISO 15924 code. */
    val overrides: Map<String, FontFamily> = emptyMap()

    /** The hand font. A single weight; never synthesize bold or italic from it. */
    val family: FontFamily = FontFamily(Font(R.font.hand_regular, FontWeight.Normal))

    /**
     * Hand-font sizes are scaled up against Material's type scale: the hand font's lowercase
     * letters are about a third of an em high (0.335), the system sans' about half (0.53), and
     * most text is lowercase (titles all of it). 1.45 was chosen for Umweg Hand 1.100 from the
     * gallery (tools/gallery), at font scale 1.0 and 2.0: body text reads comfortably, and a line
     * holds about a tenth fewer letters than the sans' at Material's size; more would cost words
     * per line. Its capitals and digits are as tall as the sans', so they come out larger.
     */
    const val SIZE_SCALE: Float = 1.45f

    @Volatile
    private var coverage: FontCoverage? = null

    /**
     * The code points the hand font has a glyph for, read once from the font resource itself, so
     * that it cannot differ from what is drawn. Null when the resource could not be read: that is
     * unknown, not "nothing is covered" (the failure is logged once and not tried again).
     */
    fun codePoints(resources: Resources): Set<Int>? = fontCoverage(resources).codePoints()

    /**
     * [codePoints] as a lookup for text that is drawn, one character at a time: made once, with
     * the one read. Null when the font could not be read (unknown).
     */
    fun coverage(resources: Resources): HandCoverage? = fontCoverage(resources).lookup()

    // A font resource is a file like a drawable's, and opens as a stream; lint expects R.raw for it.
    @SuppressLint("ResourceType")
    private fun fontCoverage(resources: Resources): FontCoverage =
        coverage ?: FontCoverage { resources.openRawResource(R.font.hand_regular) }.also { coverage = it }

    /**
     * Whether the hand font draws every character of [text] itself, none of it from the system's
     * fallback font (which a place's name in Thai, Devanagari or with stacked Vietnamese marks
     * gets). Characters that [draw nothing][drawsNothing] do not count.
     * Not known (the font could not be read) counts as not covered: the safe answer.
     */
    fun covers(text: String, resources: Resources): Boolean = codePoints(resources)?.let { covers(text, it) } == true

    internal fun covers(text: String, codePoints: Set<Int>): Boolean = text.codePoints().allMatch { it in codePoints || drawsNothing(it) }

    /**
     * Whether [codePoint] draws nothing of its own, so that no font needs a glyph for it: control,
     * format and space characters (a newline, a bidi mark, a joiner, a no-break space).
     */
    fun drawsNothing(codePoint: Int): Boolean = when (Character.getType(codePoint)) {
        Character.CONTROL.toInt(), Character.FORMAT.toInt(), Character.SPACE_SEPARATOR.toInt() -> true
        else -> false
    }

    fun forScript(script: String): UiFont = when (script) {
        in coveredScripts -> UiFont(family, isHand = true)
        else -> UiFont(overrides[script] ?: FontFamily.SansSerif, isHand = false)
    }
}

/**
 * The code points of a font read from [open] the first time they are asked for, and that one
 * answer kept: a font that cannot be read is logged once (no user-facing text) and not read
 * again for every title, which would also quietly set every title at Material's line height.
 */
internal class FontCoverage(private val open: () -> InputStream) {
    private var read = false
    private var points: Set<Int>? = null
    private var lookup: HandCoverage? = null

    @Synchronized
    fun codePoints(): Set<Int>? {
        if (!read) {
            points = try {
                open().use { TrueTypeCmap.read(it.readBytes()) }
            } catch (e: Exception) {
                Log.w("HandFont", "cannot read the hand font's code points; titles keep Material's line height, and letters it lacks its size", e)
                null
            }
            lookup = points?.let(::HandCoverage)
            read = true
        }
        return points
    }

    /** [codePoints] as a [HandCoverage], made once with them. */
    @Synchronized
    fun lookup(): HandCoverage? {
        codePoints()
        return lookup
    }
}

/**
 * Which characters the hand font draws itself, one bit per code point: a lookup that boxes
 * nothing, for text that is drawn character by character (see
 * [app.brokoli5191.umweg.core.design.text.fallbackRuns]). [HandFont.coverage] makes it once.
 */
class HandCoverage(codePoints: Iterable<Int>) {
    private val bits = BitSet().apply { for (point in codePoints) if (point >= 0) set(point) }

    /** Whether the hand font has a glyph for [codePoint]. */
    fun has(codePoint: Int): Boolean = codePoint >= 0 && bits.get(codePoint)
}

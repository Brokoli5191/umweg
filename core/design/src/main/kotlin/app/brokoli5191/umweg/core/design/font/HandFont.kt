package app.brokoli5191.umweg.core.design.font

import android.annotation.SuppressLint
import android.content.res.Resources
import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import app.brokoli5191.umweg.core.design.R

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
    private var drawn: Set<Int>? = null

    /**
     * The code points the hand font has a glyph for, read once from the font resource itself, so
     * that it cannot differ from what is drawn. Empty if the resource cannot be read, which makes
     * every text count as not covered.
     */
    // A font resource is a file like a drawable's, and opens as a stream; lint expects R.raw for it.
    @SuppressLint("ResourceType")
    fun codePoints(resources: Resources): Set<Int> {
        drawn?.let { return it }
        val read = try {
            resources.openRawResource(R.font.hand_regular).use { TrueTypeCmap.read(it.readBytes()) }
        } catch (_: Exception) {
            emptySet()
        }
        if (read.isNotEmpty()) drawn = read
        return read
    }

    /**
     * Whether the hand font draws every character of [text] itself, none of it from the system's
     * fallback font (which a place's name in Thai, Devanagari or with stacked Vietnamese marks
     * gets). Characters that draw nothing (control and format characters) do not count.
     */
    fun covers(text: String, resources: Resources): Boolean = covers(text, codePoints(resources))

    internal fun covers(text: String, codePoints: Set<Int>): Boolean = text.codePoints().allMatch {
        it in codePoints || Character.getType(it).let { type -> type == Character.CONTROL.toInt() || type == Character.FORMAT.toInt() }
    }

    fun forScript(script: String): UiFont = when (script) {
        in coveredScripts -> UiFont(family, isHand = true)
        else -> UiFont(overrides[script] ?: FontFamily.SansSerif, isHand = false)
    }
}

package app.brokoli5191.umweg.core.design.font

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import app.brokoli5191.umweg.core.design.R

/** The family for titles, the wordmark and buttons, and whether it is the hand font itself. */
@Immutable
data class TitleFont(val family: FontFamily, val isHand: Boolean)

/**
 * The one place that resolves the hand font ("Umweg Hand", `design/font/hand_regular.ttf`).
 *
 * The hand font covers Latin only. Each language declares the ISO 15924 script of its
 * strings in `R.string.ui_script`; a script the hand font does not cover uses its entry in
 * [overrides], or the system sans. Every override must also be named in docs/ASSETS.md.
 * `FontCoverageTest` enforces both.
 */
object HandFont {
    /** ISO 15924 codes of the scripts the hand font covers. */
    val coveredScripts: Set<String> = setOf("Latn")

    /** Override families for scripts the hand font does not cover, keyed by ISO 15924 code. */
    val overrides: Map<String, FontFamily> = emptyMap()

    /** The hand font. A single weight; never synthesize bold or italic from it. */
    val family: FontFamily = FontFamily(Font(R.font.hand_regular, FontWeight.Normal))

    /**
     * Hand-font sizes are scaled up against Material's type scale: the hand font's x-height
     * is 0.33 em, the system sans' about 0.53 em, and titles are lowercase.
     */
    const val SIZE_SCALE: Float = 1.45f

    fun forScript(script: String): TitleFont = when (script) {
        in coveredScripts -> TitleFont(family, isHand = true)
        else -> TitleFont(overrides[script] ?: FontFamily.SansSerif, isHand = false)
    }
}

package app.brokoli5191.umweg

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The motion follows the system's animation scale, which "remove animations" sets to 0
 * (docs/SPEC.md, section 2, "Motion"). Compose's animations read it by themselves; what runs
 * on a clock of its own has to ask: the map camera animates only behind
 * `ValueAnimator.areAnimatorsEnabled()`, pictures fade in only through `WebPicture`, which asks
 * the same, and nothing is animated frame by frame by hand, out of reach of the scale.
 */
class ReducedMotionTest {
    @Test
    fun `the camera glides only while animations are on`() {
        val offenders = matches(CAMERA_GLIDE).filterNot { it.text.contains(ANIMATIONS_ON) }
        assertTrue("Camera animations without a check for the system's setting:\n" + offenders.joinToString("\n"), offenders.isEmpty())
    }

    @Test
    fun `pictures fade in only through WebPicture`() {
        val fades = matches(CROSSFADE)
        val offenders = fades.filterNot { it.file.name == "WebPicture.kt" && it.text.contains("crossfade(fade)") }
        assertTrue("Coil crossfades outside WebPicture:\n" + offenders.joinToString("\n"), offenders.isEmpty())
        assertTrue("WebPicture no longer fades", fades.isNotEmpty())
        val picture = uiSources().single { it.name == "WebPicture.kt" }.readText()
        assertTrue("WebPicture fades without asking the system", picture.contains("val fade = ValueAnimator.$ANIMATIONS_ON"))
    }

    @Test
    fun `nothing is animated frame by frame`() {
        val offenders = matches(FRAME_LOOP)
        assertTrue("Animations driven by hand:\n" + offenders.joinToString("\n"), offenders.isEmpty())
    }

    @Test
    fun `the checks recognize what they look for`() {
        assertEquals(2, listOf("map.animateCamera(update, 300)", "map.easeCamera(update)").count(CAMERA_GLIDE::containsMatchIn))
        assertEquals(0, listOf("map.moveCamera(update)", "animateCameraLater").count(CAMERA_GLIDE::containsMatchIn))
        assertEquals(2, listOf(".crossfade(true)", "crossfade (300)").count(CROSSFADE::containsMatchIn))
        assertEquals(2, listOf("withFrameNanos { }", "withFrameMillis {").count(FRAME_LOOP::containsMatchIn))
    }

    private class Match(val file: File, val line: Int, val text: String) {
        override fun toString() = "${where(file, line)}: ${text.trim()}"
    }

    /** The lines of the UI sources [pattern] is found in. */
    private fun matches(pattern: Regex): List<Match> =
        uiSources().flatMap { file ->
            file.readLines().mapIndexedNotNull { i, text ->
                if (pattern.containsMatchIn(text)) Match(file, i + 1, text) else null
            }
        }

    private companion object {
        const val ANIMATIONS_ON = "areAnimatorsEnabled()"
        val CAMERA_GLIDE = Regex("""\b(animate|ease)Camera\s*\(""")
        val CROSSFADE = Regex("""\bcrossfade\s*\(""")
        val FRAME_LOOP = Regex("""\bwithFrame(Nanos|Millis)\b""")
    }
}

package app.brokoli5191.umweg.feature.navigate

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Composer
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.currentComposer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.FontScale
import androidx.compose.ui.test.LayoutDirection
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.then
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import java.io.File
import kotlin.math.abs
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Temporary, not committed: finds preview sizes for the fix round's states. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class W7RoundSearch4 {
    @get:Rule
    val compose = createComposeRule()

    private val density get() = RuntimeEnvironment.getApplication().resources.displayMetrics.density
    private fun string(id: Int) = RuntimeEnvironment.getApplication().getString(id)

    private var w by mutableStateOf(360)
    private var h by mutableStateOf(640)
    private var scale by mutableStateOf(1f)
    private var name by mutableStateOf("PassingLargeFontPreview")

    @Composable
    private fun preview(name: String) {
        val method = Class.forName("app.brokoli5191.umweg.feature.navigate.NavigateScreenPreviewsKt")
            .getDeclaredMethod(name, Composer::class.java, Int::class.javaPrimitiveType)
        method.isAccessible = true
        method.invoke(null, currentComposer, 0)
    }

    private fun nodes(m: SemanticsMatcher) = compose.onAllNodes(m, useUnmergedTree = true).fetchSemanticsNodes()

    private fun row(dir: LayoutDirection): String {
        val d = density
        val banner = nodes(hasTestTag(BannerTag)).singleOrNull()?.boundsInRoot
        val bar = nodes(hasTestTag(BarTag)).single().boundsInRoot
        val free = if (banner != null) (bar.top - banner.bottom) / d else -1f
        val fit = nodes(SemanticsMatcher.keyIsDefined(WalkFitKey)).singleOrNull()?.config?.get(WalkFitKey)
        val card = nodes(hasTestTag(PassingTag)).singleOrNull()
        val shown = card?.layoutInfo?.isPlaced == true && card.size.height > 0
        val place = nodes(SemanticsMatcher.keyIsDefined(AttributionTargetKey)).singleOrNull()?.config?.get(AttributionTargetKey)
        var i = "-"
        if (place != null) {
            val end = place.calculateEndPadding(dir).value
            val bottom = h - place.calculateBottomPadding().value
            val left = if (dir == LayoutDirection.Ltr) w - end - 48f else end
            val target = Rect(left * d, (bottom - 48f) * d, (left + 48f) * d, bottom * d)
            val eye = nodes(hasContentDescription(string(R.string.nav_others))).single().boundsInRoot
            val buttons = listOfNotNull(eye, nodes(hasContentDescription(string(R.string.nav_recenter))).singleOrNull()?.boundsInRoot)
            i = when {
                buttons.any { abs(it.center.y - target.center.y) <= 0.5f } -> "row"
                abs(eye.center.x - target.center.x) <= 0.5f && abs(eye.top - 12f * d - target.bottom) <= 0.5f -> "above"
                else -> "other"
            }
        }
        val titleW = card?.let { c ->
            nodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult)).filter { n ->
                var p: SemanticsNode? = n.parent
                var inside = false
                while (p != null) { if (p.id == c.id) inside = true; p = p.parent }
                inside && n.layoutInfo.isPlaced
            }.maxOfOrNull { it.size.width / d }
        } ?: -1f
        return "$name\t${w}x$h\t$scale\tfit=$fit\tfree=$free\tcard=$shown\tplace=${card?.size?.height?.div(d)}\ti=$i\twidestText=$titleW\tbannerBottom=${(banner?.bottom ?: 0f) / d}\tbarH=${(h * d - bar.top) / d}"
    }

    private fun search(file: String, dir: LayoutDirection, cases: List<Triple<String, Float, Pair<IntProgression, IntProgression>>>) {
        compose.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                DeviceConfigurationOverride(DeviceConfigurationOverride.LayoutDirection(dir) then DeviceConfigurationOverride.FontScale(scale)) {
                    Box(Modifier.size(w.dp, h.dp)) { key(name) { preview(name) } }
                }
            }
        }
        val out = File("/tmp/claude-0/s/622172289868/scratchpad/w7-fix/search4").apply { mkdirs() }
        val lines = mutableListOf<String>()
        try {
            for ((n, s, sizes) in cases) {
                val (widths, heights) = sizes
                for (width in widths) for (height in heights) {
                    name = n; scale = s; w = width; h = height
                    compose.waitForIdle()
                    lines += row(dir)
                }
            }
        } finally {
            File(out, file).writeText(lines.joinToString("\n") + "\n")
        }
    }

    @Test @Config(qualifiers = "ar-w1000dp-h1000dp-night-xhdpi")
    fun greyWidths() = search("grey-widths.tsv", LayoutDirection.Rtl, listOf(
        Triple("WalkingArrivalOnlyGreyRtlPreview", 2f, (220..340 step 4) to (420..420)),
        Triple("WalkingArrivalOnlyGreyRtlPreview", 2f, (220..340 step 4) to (480..480)),
        Triple("LongNameMovedBesideBarGreyRtlPreview", 2f, (440..720 step 2) to (320..320)),
    ))

    @Test @Config(qualifiers = "ar-w1000dp-h1000dp-night-xhdpi")
    fun greyHeights() = search("grey-heights.tsv", LayoutDirection.Rtl, listOf(
        Triple("PassingMovedBelowLeastGreyRtlPreview", 1f, (640..640) to (230..320 step 1)),
        Triple("LongNameMovedTooShortGreyRtlPreview", 2f, (360..360) to (290..380 step 1)),
        Triple("PassingMovedLandscapeLargeFontGreyRtlPreview", 2f, (800..800) to (330..400 step 1)),
    ))

    @Test @Config(qualifiers = "w1000dp-h1000dp-xhdpi")
    fun lightHeights() = search("light-heights.tsv", LayoutDirection.Ltr, listOf(
        Triple("PassingMovedBelowLeastPreview", 1f, (640..640) to (230..320 step 1)),
        Triple("LongNameMovedTooShortPreview", 2f, (360..360) to (290..380 step 1)),
        Triple("LongNameMovedBesideBarPreview", 2f, (440..720 step 2) to (320..320)),
    ))
}

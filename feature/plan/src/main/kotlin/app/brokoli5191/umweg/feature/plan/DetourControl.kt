package app.brokoli5191.umweg.feature.plan

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.brokoli5191.umweg.core.design.component.InkSlider
import app.brokoli5191.umweg.core.design.theme.Palette
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import java.text.NumberFormat

/** The detour levels in percent of the baseline walking time (docs/SPEC.md, flow A). */
internal val DetourPercents = listOf(0, 15, 30, 50, 80)

/**
 * The detour control: the ink slider over [DetourPercents]. The stops sit in proportion to
 * their value, so the line curls in step with the extra walking time.
 */
@Composable
internal fun DetourControl(selected: Int, onSelectedChange: (Int) -> Unit, modifier: Modifier = Modifier) {
    val locale = LocalConfiguration.current.locales[0]
    val percent = remember(locale) { NumberFormat.getPercentInstance(locale) }
    val direct = stringResource(R.string.detour_direct)
    val spoken = DetourPercents.map { p -> if (p == 0) direct else stringResource(R.string.detour_more, percent.format(p / 100.0)) }
    val stops = remember { DetourPercents.map { it / DetourPercents.last().toFloat() } }
    InkSlider(
        stops = stops,
        selectedStop = selected,
        onSelectedStopChange = onSelectedChange,
        contentDescription = stringResource(R.string.detour_control),
        startLabel = direct,
        endLabel = stringResource(R.string.detour_long_way),
        stopLabel = { spoken[it] },
        modifier = modifier,
    )
}

/** Every stop, top to bottom, to compare how the line curls. */
@Composable
private fun DetourStops() {
    Column(
        Modifier.background(UmwegTheme.colors.paperRaised).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        for (stop in DetourPercents.indices) {
            var selected by remember { mutableIntStateOf(stop) }
            DetourControl(selected, { selected = it })
        }
    }
}

@Preview(name = "paper", widthDp = 360)
@Composable
private fun DetourControlPaperPreview() {
    UmwegTheme(Palette.Light) { DetourStops() }
}

@Preview(name = "night", widthDp = 360, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun DetourControlNightPreview() {
    UmwegTheme(Palette.Dark) { DetourStops() }
}

@Preview(name = "grey", widthDp = 360, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun DetourControlGreyPreview() {
    UmwegTheme(Palette.Grey) { DetourStops() }
}

@Preview(name = "rtl", widthDp = 360, locale = "ar")
@Composable
private fun DetourControlRtlPreview() {
    UmwegTheme(Palette.Light) { DetourStops() }
}

@Preview(name = "de", widthDp = 360, locale = "de")
@Composable
private fun DetourControlGermanPreview() {
    UmwegTheme(Palette.Light) { DetourStops() }
}

@Preview(name = "pseudo en-XA", widthDp = 360, locale = "en-rXA")
@Composable
private fun DetourControlPseudoPreview() {
    UmwegTheme(Palette.Light) { DetourStops() }
}

@Preview(name = "pseudo ar-XB, night", widthDp = 360, locale = "ar-rXB", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun DetourControlPseudoRtlPreview() {
    UmwegTheme(Palette.Dark) { DetourStops() }
}

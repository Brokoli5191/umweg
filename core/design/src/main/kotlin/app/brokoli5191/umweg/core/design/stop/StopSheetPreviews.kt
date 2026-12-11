package app.brokoli5191.umweg.core.design.stop

import android.content.res.Configuration
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.datasource.LoremIpsum
import androidx.compose.ui.unit.dp
import app.brokoli5191.umweg.core.design.theme.Palette
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.poi.Attribution
import app.brokoli5191.umweg.core.wander.poi.Category
import app.brokoli5191.umweg.core.wander.poi.Image
import app.brokoli5191.umweg.core.wander.poi.Member
import app.brokoli5191.umweg.core.wander.poi.Poi
import app.brokoli5191.umweg.core.wander.poi.SourceKind
import app.brokoli5191.umweg.core.wander.poi.Text

// Previews of the stop sheet's content in the three appearances, in German, right-to-left and
// in the pseudo locales. The places are made up and the text is filler; previews leave the picture's
// frame empty.

@Preview(name = "stop, paper", showBackground = true)
@Composable
private fun WikipediaPaperPreview() = StopPreview(Palette.Light, PreviewStops.wikipedia)

@Preview(name = "stop, night", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun WikipediaNightPreview() = StopPreview(Palette.Dark, PreviewStops.wikipedia)

@Preview(name = "text from elsewhere, paper, de", showBackground = true, locale = "de")
@Composable
private fun CreditedPaperPreview() = StopPreview(Palette.Light, PreviewStops.credited)

@Preview(name = "text from elsewhere, night, rtl", showBackground = true, locale = "ar", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun CreditedNightRtlPreview() = StopPreview(Palette.Dark, PreviewStops.credited)

@Preview(name = "city data, paper, de", showBackground = true, locale = "de")
@Composable
private fun CityDataPaperPreview() = StopPreview(Palette.Light, PreviewStops.cityData)

@Preview(name = "hand-picked, night", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun CuratedNightPreview() = StopPreview(Palette.Dark, PreviewStops.curated)

@Preview(name = "bundle, paper", showBackground = true)
@Composable
private fun BundlePaperPreview() = StopPreview(Palette.Light, PreviewStops.bundle)

@Preview(name = "bundle, night, de", showBackground = true, locale = "de", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun BundleNightPreview() = StopPreview(Palette.Dark, PreviewStops.bundle)

@Preview(name = "stop, grey", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun WikipediaGreyPreview() = StopPreview(Palette.Grey, PreviewStops.wikipedia)

@Preview(name = "text from elsewhere, grey, de", showBackground = true, locale = "de", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun CreditedGreyPreview() = StopPreview(Palette.Grey, PreviewStops.credited)

@Preview(name = "city data, grey, rtl", showBackground = true, locale = "ar", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun CityDataGreyRtlPreview() = StopPreview(Palette.Grey, PreviewStops.cityData)

@Preview(name = "hand-picked, grey", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun CuratedGreyPreview() = StopPreview(Palette.Grey, PreviewStops.curated)

@Preview(name = "bundle, grey", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun BundleGreyPreview() = StopPreview(Palette.Grey, PreviewStops.bundle)

@Preview(name = "text from elsewhere, pseudo en-XA", showBackground = true, locale = "en-rXA")
@Composable
private fun CreditedPseudoPreview() = StopPreview(Palette.Light, PreviewStops.credited)

@Preview(name = "city data, pseudo ar-XB, night", showBackground = true, locale = "ar-rXB", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun CityDataPseudoRtlPreview() = StopPreview(Palette.Dark, PreviewStops.cityData)

// Each paragraph of a text in two scripts runs in its own direction and stands at its own start.
@Preview(name = "two scripts, paper", showBackground = true)
@Composable
private fun TwoScriptsPaperPreview() = StopPreview(Palette.Light, PreviewStops.twoScripts)

@Preview(name = "two scripts, night, rtl", showBackground = true, locale = "ar", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun TwoScriptsNightRtlPreview() = StopPreview(Palette.Dark, PreviewStops.twoScripts)

@Preview(name = "two scripts, grey", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun TwoScriptsGreyPreview() = StopPreview(Palette.Grey, PreviewStops.twoScripts)

@Preview(name = "inscription, two-line title, paper", showBackground = true)
@Composable
private fun InscriptionPaperPreview() = StopPreview(Palette.Light, PreviewStops.inscription)

@Preview(name = "inscription, two-line title, night", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun InscriptionNightPreview() = StopPreview(Palette.Dark, PreviewStops.inscription)

@Preview(name = "inscription, two-line title, grey", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun InscriptionGreyPreview() = StopPreview(Palette.Grey, PreviewStops.inscription)

@Composable
private fun StopPreview(palette: Palette, stop: Poi) {
    UmwegTheme(palette) {
        Surface(color = UmwegTheme.colors.paperRaised, contentColor = UmwegTheme.colors.ink) {
            StopDetails(stop, Modifier.padding(top = 24.dp))
        }
    }
}

private object PreviewStops {
    private val filler = LoremIpsum(48).values.first()
    private val here = LatLon(47.0, 9.0)
    private val wikipediaText = Attribution(SourceKind.Wikipedia, "CC BY-SA 4.0", link = "https://example.org/wiki/Tarnwick")

    val wikipedia = Poi(
        id = "preview:1",
        category = Category.Fountain,
        position = here,
        attribution = wikipediaText,
        name = "Tarnwick",
        text = Text(filler),
        image = Image(
            url = "https://example.org/tarnwick.jpg",
            license = "CC BY 4.0",
            credit = "Wren Holloway",
            page = "https://example.org/file/tarnwick.jpg",
        ),
    )

    val credited = Poi(
        id = "preview:2",
        category = Category.Art,
        position = here,
        attribution = Attribution(SourceKind.OpenStreetMap, "ODbL", link = "https://example.org/node/1"),
        name = "Quillmere",
        text = Text(filler, credit = wikipediaText),
    )

    val cityData = Poi(
        id = "preview:3",
        category = Category.Tree,
        position = here,
        attribution = Attribution(SourceKind.CityData, "CC BY 4.0", name = "Larkmoor OGD", link = "https://example.org/data"),
    )

    /** Eleven places at one spot: eight names are listed, the rest counted. */
    val bundle = Poi(
        id = "preview:5",
        category = Category.Historic,
        position = here,
        attribution = Attribution(SourceKind.OpenStreetMap, "ODbL", link = "https://example.org/node/5"),
        members = listOf(
            "Ansel Verrick", "Brisa Tolland", "Corwin Ashdale", "Dara Quenby", "Edda Marlowe", "Florin Hask",
            "Gwen Pellam", "Hale Brannock", null, null, null,
        ).mapIndexed { i, name -> Member("preview:5$i", name) },
        group = "preview",
    )

    /** Filler in the Hebrew script, no language's words: its letters (U+05D0 to U+05EA) in words of three to six. */
    private val rightToLeftFiller = List(16) { w -> String(CharArray(3 + w % 4) { i -> '\u05D0' + (w * 7 + i * 5) % 27 }) }.joinToString(" ", postfix = ".")

    /** Words written on a memorial in two scripts: a right-to-left paragraph, then a left-to-right one. */
    val twoScripts = Poi(
        id = "preview:6",
        category = Category.Historic,
        position = here,
        attribution = Attribution(SourceKind.OpenStreetMap, "ODbL", link = "https://example.org/node/6"),
        name = "Quillmere",
        text = Text(rightToLeftFiller + "\n" + LoremIpsum(24).values.first() + ".", inscription = true),
    )

    private val rows = filler.split(' ').chunked(7).take(5).map { it.joinToString(" ") }

    /**
     * A plaque: a title that wraps to two lines, and an inscription as a plaque sets it, rows
     * with a space before the break: a first row in a script written right to left (made-up
     * letters, in alphabet order), then rows in Latin that flow into one sentence.
     */
    val inscription = Poi(
        id = "preview:7",
        category = Category.Historic,
        position = here,
        attribution = Attribution(SourceKind.OpenStreetMap, "ODbL", link = "https://example.org/node/7"),
        name = "Tarnwick Quillmere Brightwater Larkmoor Hollowfen",
        text = Text(
            ("אבג דהו זחט יכל מנס עפצ קרש." + "\n" + rows.joinToString(" \n")).trimEnd(),
            inscription = true,
        ),
        image = Image(url = "https://example.org/plaque.jpg", license = "CC BY 4.0", credit = "Wren Holloway", page = "https://example.org/file/plaque.jpg"),
    )

    val curated = Poi(
        id = "preview:4",
        category = Category.Curiosity,
        position = here,
        attribution = Attribution(SourceKind.Curated),
        name = "Brightwater",
        text = Text(filler),
        curated = true,
    )
}

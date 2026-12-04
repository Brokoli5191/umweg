package app.brokoli5191.umweg.feature.settings

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import app.brokoli5191.umweg.core.city.CityPacks
import app.brokoli5191.umweg.core.data.settings.Appearance
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import app.brokoli5191.umweg.core.wander.poi.Category

// Previews of the settings pages in both themes, in German, right-to-left and in the pseudo
// locales. The city is made up.

@Preview(name = "settings, paper", showBackground = true, heightDp = 1400)
@Composable
private fun SettingsPaperPreview() = SettingsPreview(dark = false)

@Preview(name = "settings, night, de", showBackground = true, heightDp = 1400, locale = "de", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SettingsNightPreview() = SettingsPreview(dark = true)

@Preview(name = "settings, rtl", showBackground = true, heightDp = 1400, locale = "ar")
@Composable
private fun SettingsRtlPreview() = SettingsPreview(dark = false)

@Preview(name = "settings, pseudo en-XA", showBackground = true, heightDp = 1400, locale = "en-rXA")
@Composable
private fun SettingsPseudoPreview() = SettingsPreview(dark = false)

@Preview(name = "settings, pseudo ar-XB, night", showBackground = true, heightDp = 1400, locale = "ar-rXB", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SettingsPseudoRtlPreview() = SettingsPreview(dark = true)

@Preview(name = "cities, paper, de", showBackground = true, locale = "de")
@Composable
private fun CitiesPaperPreview() = UmwegTheme(darkTheme = false) { CitiesScreen(PreviewSettings.state, onBack = {}) }

@Preview(name = "cities, night", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun CitiesNightPreview() = UmwegTheme(darkTheme = true) { CitiesScreen(PreviewSettings.state, onBack = {}) }

@Preview(name = "cities, rtl", showBackground = true, locale = "ar")
@Composable
private fun CitiesRtlPreview() = UmwegTheme(darkTheme = false) { CitiesScreen(PreviewSettings.state, onBack = {}) }

@Preview(name = "cities, none, pseudo en-XA", showBackground = true, locale = "en-rXA")
@Composable
private fun NoCitiesPseudoPreview() = UmwegTheme(darkTheme = false) { CitiesScreen(PreviewSettings.state.copy(cities = emptyList()), onBack = {}) }

@Preview(name = "attribution, paper", showBackground = true, heightDp = 1400)
@Composable
private fun AttributionPaperPreview() = UmwegTheme(darkTheme = false) { AttributionScreen(PreviewSettings.state, onBack = {}) }

@Preview(name = "attribution, night, de", showBackground = true, heightDp = 1400, locale = "de", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun AttributionNightPreview() = UmwegTheme(darkTheme = true) { AttributionScreen(PreviewSettings.state, onBack = {}) }

@Preview(name = "attribution, rtl, night", showBackground = true, heightDp = 1400, locale = "ar", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun AttributionRtlPreview() = UmwegTheme(darkTheme = true) { AttributionScreen(PreviewSettings.state, onBack = {}) }

@Preview(name = "attribution, pseudo ar-XB", showBackground = true, heightDp = 1400, locale = "ar-rXB")
@Composable
private fun AttributionPseudoPreview() = UmwegTheme(darkTheme = false) { AttributionScreen(PreviewSettings.state, onBack = {}) }

@Composable
private fun SettingsPreview(dark: Boolean) = UmwegTheme(darkTheme = dark) {
    SettingsScreen(PreviewSettings.state, PreviewSettings.actions, onOpen = {}, onBack = {})
}

private object PreviewSettings {
    private val city = CityPacks.parsePack(
        """
        {
          "id": "brightwater",
          "names": { "en": "Brightwater" },
          "languages": ["en"],
          "area": { "type": "Polygon", "coordinates": [[[0, 0], [1, 0], [1, 1], [0, 1], [0, 0]]] },
          "timezone": "UTC",
          "sources": [
            {
              "id": "trees", "type": "geojson-url", "url": "", "license": "CC BY 4.0",
              "names": { "en": "Brightwater street trees" },
              "notice": "Data: Brightwater open data",
              "fields": { "category": { "value": "tree" } }
            },
            {
              "id": "art", "type": "geojson-url", "url": "", "license": "CC0 1.0",
              "names": { "en": "Brightwater public art" },
              "fields": { "category": { "value": "art" } }
            }
          ],
          "attribution": [{ "text": "Data: Brightwater open data", "license": "CC BY 4.0" }]
        }
        """.trimIndent(),
    )

    val state = SettingsUiState(
        appearance = Appearance.System,
        languages = listOf("en", "de"),
        language = "de",
        icons = LauncherIcon.entries,
        icon = LauncherIcon.HandDrawn,
        hidden = setOf(Category.Tree),
        cities = listOf(city),
        version = "0.1.0",
        repoUrl = "",
    )

    val actions = object : SettingsActions {
        override fun onAppearanceChange(appearance: Appearance) = Unit

        override fun onLanguageChange(tag: String?) = Unit

        override fun onIconChange(icon: LauncherIcon) = Unit

        override fun onCategoryShownChange(category: Category, shown: Boolean) = Unit
    }
}

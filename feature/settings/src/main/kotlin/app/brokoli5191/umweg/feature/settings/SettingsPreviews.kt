package app.brokoli5191.umweg.feature.settings

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import app.brokoli5191.umweg.core.city.CityPacks
import app.brokoli5191.umweg.core.data.settings.Appearance
import app.brokoli5191.umweg.core.design.theme.Palette
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import app.brokoli5191.umweg.core.wander.poi.Category

// Previews of the settings pages in the three appearances, in German, right-to-left and in the
// pseudo locales. The city, and the libraries and licenses, are made up.

@Preview(name = "settings, paper", showBackground = true, heightDp = 1400)
@Composable
private fun SettingsPaperPreview() = SettingsPreview(Palette.Light)

@Preview(name = "settings, night, de", showBackground = true, heightDp = 1400, locale = "de", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SettingsNightPreview() = SettingsPreview(Palette.Dark)

@Preview(name = "settings, grey", showBackground = true, heightDp = 1400, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SettingsGreyPreview() = SettingsPreview(Palette.Grey)

@Preview(name = "settings, grey, rtl", showBackground = true, heightDp = 1400, locale = "ar", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SettingsGreyRtlPreview() = SettingsPreview(Palette.Grey)

@Preview(name = "settings, rtl", showBackground = true, heightDp = 1400, locale = "ar")
@Composable
private fun SettingsRtlPreview() = SettingsPreview(Palette.Light)

@Preview(name = "settings, pseudo en-XA", showBackground = true, heightDp = 1400, locale = "en-rXA")
@Composable
private fun SettingsPseudoPreview() = SettingsPreview(Palette.Light)

@Preview(name = "settings, pseudo ar-XB, night", showBackground = true, heightDp = 1400, locale = "ar-rXB", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SettingsPseudoRtlPreview() = SettingsPreview(Palette.Dark)

@Preview(name = "cities, paper, de", showBackground = true, locale = "de")
@Composable
private fun CitiesPaperPreview() = UmwegTheme(Palette.Light) { CitiesScreen(PreviewSettings.state, onBack = {}) }

@Preview(name = "cities, night", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun CitiesNightPreview() = UmwegTheme(Palette.Dark) { CitiesScreen(PreviewSettings.state, onBack = {}) }

@Preview(name = "cities, grey", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun CitiesGreyPreview() = UmwegTheme(Palette.Grey) { CitiesScreen(PreviewSettings.state, onBack = {}) }

@Preview(name = "cities, rtl", showBackground = true, locale = "ar")
@Composable
private fun CitiesRtlPreview() = UmwegTheme(Palette.Light) { CitiesScreen(PreviewSettings.state, onBack = {}) }

@Preview(name = "cities, none, pseudo en-XA", showBackground = true, locale = "en-rXA")
@Composable
private fun NoCitiesPseudoPreview() = UmwegTheme(Palette.Light) { CitiesScreen(PreviewSettings.state.copy(cities = emptyList()), onBack = {}) }

// A city and its data sets named in a script the hand font lacks, set at the fallback font's own size.

@Preview(name = "cities, other scripts, paper", showBackground = true)
@Composable
private fun CitiesScriptsPaperPreview() = UmwegTheme(Palette.Light) { CitiesScreen(PreviewSettings.scripts, onBack = {}) }

@Preview(name = "cities, other scripts, night, de", showBackground = true, locale = "de", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun CitiesScriptsNightPreview() = UmwegTheme(Palette.Dark) { CitiesScreen(PreviewSettings.scripts, onBack = {}) }

@Preview(name = "cities, other scripts, grey", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun CitiesScriptsGreyPreview() = UmwegTheme(Palette.Grey) { CitiesScreen(PreviewSettings.scripts, onBack = {}) }

@Preview(name = "attribution, paper", showBackground = true, heightDp = 1400)
@Composable
private fun AttributionPaperPreview() = UmwegTheme(Palette.Light) { AttributionScreen(PreviewSettings.state, onLicenses = {}, onBack = {}) }

@Preview(name = "attribution, night, de", showBackground = true, heightDp = 1400, locale = "de", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun AttributionNightPreview() = UmwegTheme(Palette.Dark) { AttributionScreen(PreviewSettings.state, onLicenses = {}, onBack = {}) }

@Preview(name = "attribution, grey", showBackground = true, heightDp = 1400, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun AttributionGreyPreview() = UmwegTheme(Palette.Grey) { AttributionScreen(PreviewSettings.state, onLicenses = {}, onBack = {}) }

@Preview(name = "attribution, rtl, night", showBackground = true, heightDp = 1400, locale = "ar", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun AttributionRtlPreview() = UmwegTheme(Palette.Dark) { AttributionScreen(PreviewSettings.state, onLicenses = {}, onBack = {}) }

@Preview(name = "attribution, pseudo ar-XB", showBackground = true, heightDp = 1400, locale = "ar-rXB")
@Composable
private fun AttributionPseudoPreview() = UmwegTheme(Palette.Light) { AttributionScreen(PreviewSettings.state, onLicenses = {}, onBack = {}) }

@Preview(name = "licenses, paper", showBackground = true)
@Composable
private fun LicensesPaperPreview() = UmwegTheme(Palette.Light) { LicensesScreen(PreviewSettings.licenses, onOpen = {}, onBack = {}) }

@Preview(name = "licenses, night, de", showBackground = true, locale = "de", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun LicensesNightPreview() = UmwegTheme(Palette.Dark) { LicensesScreen(PreviewSettings.licenses, onOpen = {}, onBack = {}) }

@Preview(name = "licenses, grey, de", showBackground = true, locale = "de", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun LicensesGreyPreview() = UmwegTheme(Palette.Grey) { LicensesScreen(PreviewSettings.licenses, onOpen = {}, onBack = {}) }

@Preview(name = "licenses, pseudo ar-XB", showBackground = true, locale = "ar-rXB")
@Composable
private fun LicensesPseudoRtlPreview() = UmwegTheme(Palette.Light) { LicensesScreen(PreviewSettings.licenses, onOpen = {}, onBack = {}) }

// The page titles at the largest font scale on a narrow phone: they wrap, and are not cut off.
@Preview(name = "attribution, 360 dp, font 2.0", showBackground = true, widthDp = 360, heightDp = 640, fontScale = 2f)
@Composable
private fun AttributionLargeFontPreview() = UmwegTheme(Palette.Light) { AttributionScreen(PreviewSettings.state, onLicenses = {}, onBack = {}) }

@Preview(
    name = "attribution, 360 dp, font 2.0, night, de",
    showBackground = true,
    widthDp = 360,
    heightDp = 640,
    fontScale = 2f,
    locale = "de",
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun AttributionLargeFontNightPreview() = UmwegTheme(Palette.Dark) { AttributionScreen(PreviewSettings.state, onLicenses = {}, onBack = {}) }

@Preview(name = "licenses, 360 dp, font 2.0", showBackground = true, widthDp = 360, heightDp = 640, fontScale = 2f)
@Composable
private fun LicensesLargeFontPreview() = UmwegTheme(Palette.Light) { LicensesScreen(PreviewSettings.licenses, onOpen = {}, onBack = {}) }

@Preview(
    name = "licenses, 360 dp, font 2.0, night, de",
    showBackground = true,
    widthDp = 360,
    heightDp = 640,
    fontScale = 2f,
    locale = "de",
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun LicensesLargeFontNightPreview() = UmwegTheme(Palette.Dark) { LicensesScreen(PreviewSettings.licenses, onOpen = {}, onBack = {}) }

@Preview(name = "license, paper", showBackground = true, heightDp = 1000)
@Composable
private fun LicensePaperPreview() = UmwegTheme(Palette.Light) { LicenseScreen(PreviewSettings.licenses[0], onBack = {}) }

@Preview(name = "license, night, de", showBackground = true, heightDp = 1000, locale = "de", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun LicenseNightPreview() = UmwegTheme(Palette.Dark) { LicenseScreen(PreviewSettings.licenses[0], onBack = {}) }

@Preview(name = "license, grey", showBackground = true, heightDp = 1000, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun LicenseGreyPreview() = UmwegTheme(Palette.Grey) { LicenseScreen(PreviewSettings.licenses[0], onBack = {}) }

@Preview(name = "license, link only, paper", showBackground = true)
@Composable
private fun LicenseLinkPaperPreview() = UmwegTheme(Palette.Light) { LicenseScreen(PreviewSettings.licenses[1], onBack = {}) }

@Preview(name = "license, link only, night", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun LicenseLinkNightPreview() = UmwegTheme(Palette.Dark) { LicenseScreen(PreviewSettings.licenses[1], onBack = {}) }

@Preview(name = "license, play services parts, paper, de", showBackground = true, heightDp = 1000, locale = "de")
@Composable
private fun PlayServicesPartsPaperPreview() = UmwegTheme(Palette.Light) { LicenseScreen(PreviewSettings.licenses[2], onBack = {}) }

@Preview(name = "license, play services parts, rtl, night", showBackground = true, heightDp = 1000, locale = "ar", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PlayServicesPartsRtlPreview() = UmwegTheme(Palette.Dark) { LicenseScreen(PreviewSettings.licenses[2], onBack = {}) }

@Composable
private fun SettingsPreview(palette: Palette) = UmwegTheme(palette) {
    // The appearance circled is the one shown.
    val appearance = when (palette) {
        Palette.Light -> Appearance.Light
        Palette.Dark -> Appearance.Dark
        Palette.Grey -> Appearance.Grey
    }
    SettingsScreen(PreviewSettings.state.copy(appearance = appearance), PreviewSettings.actions, onOpen = {}, onBack = {})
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
        loaded = true,
        appearance = Appearance.Light,
        languages = listOf("en", "de"),
        language = "de",
        icons = LauncherIcon.entries,
        icon = LauncherIcon.HandDrawn,
        hidden = setOf(Category.Tree),
        cities = listOf(city),
        version = "1.0.0",
        repoUrl = "",
    )

    /** The made-up city again, named in Greek: "Brightwater" and "Trees of Brightwater". */
    private val greekCity = CityPacks.parsePack(
        """
        {
          "id": "brightwater-greek",
          "names": { "en": "Μπράιτγουοτερ" },
          "languages": ["en"],
          "area": { "type": "Polygon", "coordinates": [[[0, 0], [1, 0], [1, 1], [0, 1], [0, 0]]] },
          "timezone": "UTC",
          "sources": [
            {
              "id": "trees", "type": "geojson-url", "url": "", "license": "CC BY 4.0",
              "names": { "en": "Δέντρα του Μπράιτγουοτερ" },
              "fields": { "category": { "value": "tree" } }
            }
          ],
          "attribution": [{ "text": "Ανοιχτά δεδομένα Μπράιτγουοτερ", "license": "CC BY 4.0" }]
        }
        """.trimIndent(),
    )

    val scripts = state.copy(cities = listOf(greekCity))

    private const val BSD_2 = """
        ### Brightwater Maps

        Copyright (c) 2026 Brightwater contributors

        Redistribution and use in source and binary forms, with or without
        modification, are permitted provided that the following conditions are
        met:

        * Redistributions of source code must retain the above copyright
          notice, this list of conditions and the following disclaimer.
        * Redistributions in binary form must reproduce the above copyright
          notice, this list of conditions and the following disclaimer in
          the documentation and/or other materials provided with the
          distribution.

        THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS
        IS" AND ANY EXPRESS OR IMPLIED WARRANTIES ARE DISCLAIMED.

        ---

        ### [Brightwater Gestures](https://example.org/gestures)

        Copyright (c) 2026 Brightwater contributors
        """

    private const val MIT = """
        The MIT License

        Copyright (c) 2026 Brightwater contributors

        Permission is hereby granted, free of charge, to any person obtaining a copy
        of this software and associated documentation files (the "Software"), to deal
        in the Software without restriction.
        """

    val licenses = listOf(
        LicenseNotice(
            id = "BSD-2-Clause",
            name = "BSD 2-Clause License",
            url = "https://opensource.org/licenses/BSD-2-Clause",
            parts = listOf("Brightwater Gestures", "Brightwater Maps"),
            texts = listOf(NoticeText(BSD_2.trimIndent())),
        ),
        LicenseNotice(
            id = "brightwater-terms",
            name = "Brightwater Software Development Kit License",
            url = "https://example.org/terms",
            parts = listOf("brightwater-location"),
            texts = emptyList(),
        ),
        LicenseNotice(
            id = "play-services-parts",
            name = "",
            url = null,
            parts = listOf("Brightwater Annotations", "Brightwater Sniffer", "Brightwater Tasks"),
            texts = listOf(
                NoticeText(MIT.trimIndent(), parts = listOf("Brightwater Sniffer")),
                NoticeText(BSD_2.trimIndent().substringBefore("---"), parts = listOf("Brightwater Annotations", "Brightwater Tasks")),
            ),
            kind = NoticeKind.PlayServicesParts,
        ),
    )

    val actions = object : SettingsActions {
        override fun onAppearanceChange(appearance: Appearance) = Unit

        override fun onLanguageChange(tag: String?) = Unit

        override fun onIconChange(icon: LauncherIcon) = Unit

        override fun onCategoryShownChange(category: Category, shown: Boolean) = Unit
    }
}

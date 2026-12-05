package app.brokoli5191.umweg.feature.settings

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import app.brokoli5191.umweg.core.city.CityPack
import app.brokoli5191.umweg.core.city.SourceSpec
import app.brokoli5191.umweg.core.design.R as DesignR

/** A line on the data and attribution page: a source, what it gives and its license, linked. */
internal data class Credit(val name: String, val detail: String?, val link: String?)

/** A [Credit] made of string resources, for the sources every walk uses. */
internal class CreditText(
    @StringRes val name: Int,
    @StringRes val detail: Int,
    @StringRes val link: Int?,
    /** The license the detail names, as its `%1$s`: the name is kept on one line. */
    @StringRes val license: Int? = null,
) {
    @Composable
    fun resolve(): Credit {
        val detail = if (license == null) stringResource(detail) else stringResource(detail, stringResource(license).unbreakable())
        return Credit(stringResource(name), detail, link?.let { stringResource(it) })
    }
}

/**
 * A license name that stays on one line: no-break spaces and no-break hyphens ("CC BY-SA 4.0").
 * The no-break hyphen (U+2011) is not in the hand font, so it cannot be in a string resource
 * (FontCoverageTest); license names are passed to the strings as arguments and made here.
 */
internal fun String.unbreakable(): String = replace(' ', '\u00A0').replace('-', '\u2011')

/** The map, OpenStreetMap and the services that answer from it (docs/DATA_SOURCES.md). */
internal val MapCredits = listOf(
    CreditText(DesignR.string.source_openstreetmap, R.string.credits_openstreetmap_detail, R.string.credits_link_openstreetmap, R.string.credits_license_odbl),
    CreditText(R.string.credits_openfreemap, R.string.credits_openfreemap_detail, R.string.credits_link_openfreemap),
    CreditText(R.string.credits_photon, R.string.credits_photon_detail, R.string.credits_link_photon),
    CreditText(R.string.credits_fossgis, R.string.credits_fossgis_detail, R.string.credits_link_fossgis),
    // FOSSGIS asks for a way to report what is wrong on the map.
    CreditText(R.string.credits_fix_the_map, R.string.credits_fix_the_map_detail, R.string.credits_link_fix_the_map),
)

/** Texts, pictures and the links between sources. */
internal val WikimediaCredits = listOf(
    CreditText(DesignR.string.source_wikipedia, R.string.credits_wikipedia_detail, R.string.credits_link_cc_by_sa, R.string.credits_license_cc_by_sa),
    CreditText(R.string.credits_commons, R.string.credits_commons_detail, R.string.credits_link_commons),
    CreditText(R.string.credits_wikidata, R.string.credits_wikidata_detail, R.string.credits_link_wikidata, R.string.credits_license_cc0),
)

/**
 * The source's notice, or null where the pack's attribution lines already say it: city packs
 * often give the same text as a source's notice and as an attribution line.
 */
internal fun SourceSpec.shownNotice(pack: CityPack): String? =
    notice?.takeIf { notice -> pack.attribution.none { it.text == notice } }

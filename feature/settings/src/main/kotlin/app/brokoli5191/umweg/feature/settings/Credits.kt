package app.brokoli5191.umweg.feature.settings

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import app.brokoli5191.umweg.core.city.CityPack
import app.brokoli5191.umweg.core.city.SourceSpec
import app.brokoli5191.umweg.core.design.R as DesignR
import app.brokoli5191.umweg.core.design.component.LinkKind
import app.brokoli5191.umweg.core.design.text.unbreakable

/** A line on the data and attribution page: a source, what it gives and its license, linked. */
internal data class Credit(
    val name: String,
    /** What the source gives and its license, as the parts of one line. */
    val detail: List<String>,
    val link: String?,
    /** What the link opens: a page at the source, or the text of a license. */
    val kind: LinkKind = LinkKind.Page,
)

/** A [Credit] made of string resources, for the sources every walk uses. */
internal class CreditText(
    @StringRes val name: Int,
    @StringRes val detail: Int,
    @StringRes val link: Int?,
    /** The license the detail names, as its `%1$s`: the name is kept on one line. */
    @StringRes val license: Int? = null,
    /** What the link opens; a license's text where the row is about a license, not a site. */
    val kind: LinkKind = LinkKind.Page,
) {
    @Composable
    fun resolve(): Credit {
        val detail = if (license == null) stringResource(detail) else stringResource(detail, stringResource(license).unbreakable())
        return Credit(stringResource(name), listOf(detail), link?.let { stringResource(it) }, kind)
    }
}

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
    CreditText(DesignR.string.source_wikipedia, R.string.credits_wikipedia_detail, R.string.credits_link_cc_by_sa, R.string.credits_license_cc_by_sa, LinkKind.License),
    CreditText(R.string.credits_commons, R.string.credits_commons_detail, R.string.credits_link_commons),
    CreditText(R.string.credits_wikidata, R.string.credits_wikidata_detail, R.string.credits_link_wikidata, R.string.credits_license_cc0),
)

/**
 * The source's notice, or null where the pack's attribution lines already say it: city packs
 * often give the same text as a source's notice and as an attribution line.
 */
internal fun SourceSpec.shownNotice(pack: CityPack): String? =
    notice?.takeIf { notice -> pack.attribution.none { it.text == notice } }

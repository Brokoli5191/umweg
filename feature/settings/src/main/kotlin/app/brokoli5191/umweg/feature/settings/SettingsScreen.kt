package app.brokoli5191.umweg.feature.settings

import android.icu.text.ListFormatter
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.brokoli5191.umweg.core.city.CityPack
import app.brokoli5191.umweg.core.data.settings.Appearance
import app.brokoli5191.umweg.core.design.component.InkFocusShape
import app.brokoli5191.umweg.core.design.component.InkPressIndication
import app.brokoli5191.umweg.core.design.component.InkRadio
import app.brokoli5191.umweg.core.design.component.InkSwitch
import app.brokoli5191.umweg.core.design.component.inkFocusRing
import app.brokoli5191.umweg.core.design.component.LinkKind
import app.brokoli5191.umweg.core.design.component.linkClickLabel
import app.brokoli5191.umweg.core.design.component.rememberLinkOpener
import app.brokoli5191.umweg.core.design.glyph.Glyph
import app.brokoli5191.umweg.core.design.glyph.GlyphIcon
import app.brokoli5191.umweg.core.design.shape.HandDrawnOutline
import app.brokoli5191.umweg.core.design.shape.handDrawnBorder
import app.brokoli5191.umweg.core.design.stop.displayLabel
import app.brokoli5191.umweg.core.design.stop.glyph
import app.brokoli5191.umweg.core.design.text.DataText
import app.brokoli5191.umweg.core.design.text.HandTitle
import app.brokoli5191.umweg.core.design.text.PartsText
import app.brokoli5191.umweg.core.design.text.unbreakable
import app.brokoli5191.umweg.core.design.text.rememberUiLocale
import app.brokoli5191.umweg.core.design.text.uiLanguageCode
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import app.brokoli5191.umweg.core.wander.poi.Category
import java.util.Locale
import app.brokoli5191.umweg.core.design.R as DesignR

/** The pages of the settings. */
enum class SettingsPage { Main, Cities, Attribution, Licenses, License }

/**
 * The settings with their read-only pages: the cities, the data and attribution, and from there
 * the open-source licenses. Back leaves a page for the one it was opened from, and the settings
 * through [onBack].
 */
@Composable
fun SettingsRoute(viewModel: SettingsViewModel, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleStartEffect(viewModel) {
        viewModel.onShown()
        onStopOrDispose {}
    }
    SettingsPages(state, viewModel, onLicensesShown = viewModel::onLicensesShown, onBack = onBack, modifier = modifier)
}

/** The pages of [SettingsRoute] over a [state]; [onLicensesShown] asks for the licenses to be read. */
@Composable
internal fun SettingsPages(
    state: SettingsUiState,
    actions: SettingsActions,
    onLicensesShown: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var page by rememberSaveable { mutableStateOf(SettingsPage.Main) }
    // The id of the license shown on the License page.
    var license by rememberSaveable { mutableStateOf<String?>(null) }
    val back: () -> Unit = {
        val parent = page.parent
        if (parent == null) onBack() else page = parent
    }
    BackHandler(onBack = back)
    LaunchedEffect(page) {
        if (page == SettingsPage.Licenses || page == SettingsPage.License) onLicensesShown()
    }
    // A license id that no license has any more (the list changed since it was opened): there is
    // nothing to show, so go back, as Back would. Not while the licenses are still being read.
    LaunchedEffect(page, license, state.licenses) {
        val licenses = state.licenses
        if (page == SettingsPage.License && licenses != null && licenses.none { it.id == license }) back()
    }
    AnimatedContent(
        targetState = page,
        modifier = modifier,
        transitionSpec = { fadeIn(tween(PAGE_FADE_IN_MS)) togetherWith fadeOut(tween(PAGE_FADE_OUT_MS)) },
        label = "settings page",
    ) { shown ->
        when (shown) {
            SettingsPage.Main -> SettingsScreen(state, actions, onOpen = { page = it }, onBack = back)
            SettingsPage.Cities -> CitiesScreen(state, onBack = back)
            SettingsPage.Attribution -> AttributionScreen(state, onLicenses = { page = SettingsPage.Licenses }, onBack = back)
            SettingsPage.Licenses -> LicensesScreen(
                state.licenses,
                onOpen = {
                    license = it.id
                    page = SettingsPage.License
                },
                onBack = back,
            )
            SettingsPage.License -> LicenseScreen(state.licenses?.firstOrNull { it.id == license }, onBack = back)
        }
    }
}

/** The page Back leaves this one for; none for the settings themselves. */
private val SettingsPage.parent: SettingsPage?
    get() = when (this) {
        SettingsPage.Main -> null
        SettingsPage.Cities, SettingsPage.Attribution -> SettingsPage.Main
        SettingsPage.Licenses -> SettingsPage.Attribution
        SettingsPage.License -> SettingsPage.Licenses
    }

/**
 * Flow D, "Settings": appearance, language, launcher icon (with both variants), the categories
 * walks pass, and the ways to the cities and the data and attribution.
 */
@Composable
fun SettingsScreen(
    state: SettingsUiState,
    actions: SettingsActions,
    onOpen: (SettingsPage) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = UmwegTheme.colors
    SettingsPageLayout(stringResource(R.string.settings_title), onBack, modifier) {
        // Until the stored settings arrive there is nothing true to show for these two.
        if (state.loaded) {
            Section(R.string.settings_appearance) {
                InkChoices(
                    options = Appearance.entries,
                    selected = state.appearance,
                    label = { stringResource(it.label) },
                    onSelect = actions::onAppearanceChange,
                )
            }
        }
        Section(R.string.settings_language) {
            LanguageChoices(state.languages, state.language, actions::onLanguageChange)
        }
        if (state.icons.size > 1) {
            Section(R.string.settings_icon) {
                InkChoices(
                    options = state.icons,
                    selected = state.icon,
                    label = { stringResource(it.label) },
                    onSelect = actions::onIconChange,
                )
                Text(
                    stringResource(R.string.settings_icon_note),
                    modifier = Modifier.padding(horizontal = PageMargin),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.inkMuted,
                )
            }
        }
        if (state.loaded) {
            Section(R.string.settings_categories) {
                for (category in SwitchableCategories) {
                    CategorySwitch(category, shown = category !in state.hidden) { actions.onCategoryShownChange(category, it) }
                }
            }
        }
        Section(R.string.settings_more) {
            PageLink(
                title = stringResource(R.string.settings_cities_link),
                detail = cityNames(state.cities),
                onClick = { onOpen(SettingsPage.Cities) },
            )
            PageLink(
                title = stringResource(R.string.settings_attribution_link),
                detail = stringResource(R.string.settings_version, state.version),
                onClick = { onOpen(SettingsPage.Attribution) },
            )
        }
    }
}

/** The city packs the app ships, each with the data sets it reads. Read-only for now. */
@Composable
fun CitiesScreen(state: SettingsUiState, onBack: () -> Unit, modifier: Modifier = Modifier) {
    SettingsPageLayout(stringResource(R.string.settings_cities), onBack, modifier) {
        if (state.cities.isEmpty()) {
            Text(
                stringResource(R.string.settings_no_cities),
                modifier = Modifier.padding(start = PageMargin, end = PageMargin, top = SectionGap),
                style = MaterialTheme.typography.bodyLarge,
                color = UmwegTheme.colors.inkMuted,
            )
        }
        for (pack in state.cities) CityCredits(pack)
    }
}

/**
 * Every source the app shows data from, with its license: the map, OpenStreetMap and the
 * services that serve it, Wikipedia and Wikimedia, the city packs; then the app's own
 * licenses, the way to the open-source licenses of what it is built with, its version and its
 * source code.
 */
@Composable
fun AttributionScreen(state: SettingsUiState, onLicenses: () -> Unit, onBack: () -> Unit, modifier: Modifier = Modifier) {
    SettingsPageLayout(stringResource(R.string.settings_attribution), onBack, modifier) {
        Section(R.string.credits_map_and_routes) {
            for (credit in MapCredits) CreditLine(credit.resolve())
        }
        Section(R.string.credits_wikimedia) {
            for (credit in WikimediaCredits) CreditLine(credit.resolve())
        }
        for (pack in state.cities) CityCredits(pack)
        Section(R.string.credits_umweg) {
            CreditLine(
                Credit(
                    name = stringResource(R.string.credits_code),
                    detail = listOf(stringResource(R.string.credits_code_detail, stringResource(R.string.credits_license_gpl).unbreakable())),
                    link = state.repoUrl.takeIf { it.isNotEmpty() },
                ),
            )
            val app = stringResource(DesignR.string.app_name)
            CreditLine(
                Credit(
                    name = stringResource(R.string.credits_artwork),
                    detail = listOf(stringResource(R.string.credits_artwork_detail, app, stringResource(R.string.credits_license_cc_by_sa).unbreakable())),
                    link = stringResource(R.string.credits_link_cc_by_sa),
                    kind = LinkKind.License,
                ),
            )
            CreditLine(
                Credit(
                    name = stringResource(R.string.credits_font),
                    detail = listOf(stringResource(R.string.credits_font_detail, app, stringResource(R.string.credits_license_ofl).unbreakable())),
                    link = stringResource(R.string.credits_link_ofl),
                    kind = LinkKind.License,
                ),
            )
            PageLink(
                title = stringResource(R.string.settings_licenses_link),
                detail = stringResource(R.string.settings_licenses_detail),
                onClick = onLicenses,
            )
            Text(
                stringResource(R.string.settings_version, state.version),
                modifier = Modifier.padding(horizontal = PageMargin, vertical = 8.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = UmwegTheme.colors.inkMuted,
            )
        }
    }
}

/**
 * A pack's name, its data sets and then its own attribution lines, each linked where it can be.
 * A source's notice is left out where an attribution line says the same.
 */
@Composable
internal fun CityCredits(pack: CityPack) {
    val languages = uiLanguages(pack)
    Column(Modifier.fillMaxWidth().padding(top = SectionGap)) {
        HandTitle(
            pack.name(languages),
            modifier = Modifier.padding(horizontal = PageMargin, vertical = 4.dp),
            style = MaterialTheme.typography.titleMedium,
            color = UmwegTheme.colors.inkMuted,
        )
        for (source in pack.sources) {
            val name = source.names.inLanguage(languages)
            // A license name is one unit: it is never broken over two lines.
            val licenseName = source.license.unbreakable()
            CreditLine(Credit(name, listOfNotNull(source.shownNotice(pack), licenseName), source.link))
        }
        for (line in pack.attribution) {
            CreditLine(Credit(line.text, listOfNotNull(line.license?.unbreakable()), line.url))
        }
    }
}

/**
 * A page of the settings: the back button and the handwritten title, which wraps over up to
 * [titleLines] lines (it is wide in the hand font, and wider with a large font), over
 * [body], on paper, clear of the system bars at the top and the sides.
 */
@Composable
internal fun SettingsPageFrame(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier,
    titleLines: Int = TITLE_LINES,
    body: @Composable ColumnScope.() -> Unit,
) {
    val colors = UmwegTheme.colors
    Column(
        modifier
            .fillMaxSize()
            .background(colors.paper)
            // Screen readers announce the page as it opens. They read it row by row, each row from
            // the start edge, but at the window's root Compose takes the left edge for the start,
            // whatever the language: a traversal group it sorts in the page's own direction.
            .semantics {
                paneTitle = title
                isTraversalGroup = true
            }
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 4.dp, end = PageMargin, top = 4.dp, bottom = 8.dp),
            verticalAlignment = Alignment.Top,
        ) {
            IconButton(onClick = onBack) {
                GlyphIcon(Glyph.UiBack, contentDescription = stringResource(R.string.settings_back))
            }
            Spacer(Modifier.width(4.dp))
            // A one-line title is centred on the button, a longer one starts level with it.
            Box(Modifier.heightIn(min = TitleRowHeight), contentAlignment = Alignment.CenterStart) {
                HandTitle(title, style = MaterialTheme.typography.headlineSmall, maxLines = titleLines)
            }
        }
        body()
    }
}

/** A page of the settings with [content] in a scrolling column, clear of the system bars. */
@Composable
internal fun SettingsPageLayout(title: String, onBack: () -> Unit, modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    SettingsPageFrame(title, onBack, modifier) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
                .padding(bottom = SectionGap),
            content = content,
        )
    }
}

/** A handwritten section title over its rows. */
@Composable
internal fun Section(@StringRes title: Int, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = SectionGap)) {
        HandTitle(
            stringResource(title),
            modifier = Modifier.padding(horizontal = PageMargin, vertical = 4.dp),
            style = MaterialTheme.typography.titleMedium,
            color = UmwegTheme.colors.inkMuted,
        )
        content()
    }
}

/**
 * A choice among a few options as lowercase words, like the labels of buttons; the chosen one is
 * circled by a hand-drawn pen line. Read out as radio buttons.
 */
@Composable
private fun <T> InkChoices(options: List<T>, selected: T, label: @Composable (T) -> String, onSelect: (T) -> Unit) {
    val colors = UmwegTheme.colors
    val locale = rememberUiLocale()
    FlowRow(
        Modifier.fillMaxWidth().padding(horizontal = PageMargin - ChoicePadding).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        // A choice's focus ring reaches past its bounds: wrapped lines keep the same gap as the choices of one line.
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEachIndexed { index, option ->
            val chosen = option == selected
            val seed = CHOICE_SEED + index
            val shape = remember(seed) { HandDrawnOutline(seed) }
            val interactions = remember { MutableInteractionSource() }
            Box(
                Modifier
                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    // The line and the focus ring are drawn outside the clip, which only bounds the ripple.
                    .inkFocusRing(interactions, colors.ink, InkFocusShape.Pill(seed))
                    .then(if (chosen) Modifier.handDrawnBorder(colors.pen, seed) else Modifier)
                    .clip(shape)
                    .selectable(
                        selected = chosen,
                        interactionSource = interactions,
                        indication = InkPressIndication,
                        role = Role.RadioButton,
                        onClick = { onSelect(option) },
                    )
                    .padding(horizontal = ChoicePadding, vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label(option).lowercase(locale),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (chosen) colors.pen else colors.inkMuted,
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * The system's language, then every language the UI is translated into, each named in itself
 * (and read out in its own language) so that it can be found from any of them.
 */
@Composable
private fun LanguageChoices(languages: List<String>, selected: String?, onSelect: (String?) -> Unit) {
    val names = remember(languages) {
        languages.map { tag -> tag to Locale.forLanguageTag(tag).let { it.getDisplayName(it).replaceFirstChar { c -> c.titlecase(it) } } }
            .sortedBy { (_, name) -> name.lowercase(Locale.ROOT) }
    }
    Column(Modifier.fillMaxWidth().selectableGroup()) {
        RadioRow(AnnotatedString(stringResource(R.string.settings_language_system)), selected == null, RADIO_SEED) { onSelect(null) }
        names.forEachIndexed { index, (tag, name) ->
            val text = buildAnnotatedString { withStyle(SpanStyle(localeList = LocaleList(tag))) { append(name) } }
            val chosen = selected != null && Locale.forLanguageTag(selected) == Locale.forLanguageTag(tag)
            RadioRow(text, chosen, RADIO_SEED + 1 + index) { onSelect(tag) }
        }
    }
}

@Composable
private fun RadioRow(text: AnnotatedString, selected: Boolean, seed: Int, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = RowMinHeight)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = PageMargin),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        InkRadio(selected, seed = seed)
        Spacer(Modifier.width(16.dp))
        // A language's name is written in that language, which can be in a script the hand font lacks.
        DataText(text, style = MaterialTheme.typography.bodyLarge, color = UmwegTheme.colors.ink)
    }
}

/** A category with its glyph and a hand-drawn switch; the whole row toggles it. */
@Composable
private fun CategorySwitch(category: Category, shown: Boolean, onChange: (Boolean) -> Unit) {
    val colors = UmwegTheme.colors
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = RowMinHeight)
            .toggleable(value = shown, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = PageMargin),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GlyphIcon(category.glyph, contentDescription = null, tint = if (shown) colors.pen else colors.inkMuted)
        Spacer(Modifier.width(16.dp))
        Text(
            category.displayLabel(),
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge,
            color = colors.ink,
        )
        InkSwitch(shown, seed = SWITCH_SEED + category.ordinal)
    }
}

/** A row that opens another settings page. */
@Composable
internal fun PageLink(title: String, detail: String, onClick: () -> Unit) {
    val colors = UmwegTheme.colors
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(min = RowMinHeight)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = PageMargin, vertical = 10.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge, color = colors.pen)
        // The detail can be data, such as the cities' names.
        if (detail.isNotEmpty()) DataText(detail, style = MaterialTheme.typography.bodyMedium, color = colors.inkMuted)
    }
}

/** One source: its name, what it gives and under which license; the whole row opens its page. */
@Composable
internal fun CreditLine(credit: Credit) {
    val colors = UmwegTheme.colors
    val open = rememberLinkOpener()
    val link = credit.link
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = RowMinHeight)
            .then(
                if (link == null) {
                    Modifier
                } else {
                    Modifier.clickable(
                        onClickLabel = linkClickLabel(credit.kind),
                        role = Role.Button,
                        onClick = { open(link) },
                    )
                },
            )
            .padding(horizontal = PageMargin, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            DataText(credit.name, style = MaterialTheme.typography.bodyLarge, color = if (link == null) colors.ink else colors.pen)
            if (credit.detail.isNotEmpty()) {
                // No automatic hyphens: they would cut a name in the detail ("OpenStreet-Map").
                PartsText(credit.detail, MaterialTheme.typography.bodyMedium.copy(hyphens = Hyphens.None), colors.inkMuted)
            }
        }
        if (link != null) {
            Spacer(Modifier.width(12.dp))
            GlyphIcon(Glyph.UiExternalLink, contentDescription = null)
        }
    }
}

/** The packs' names in the UI language, joined as the language joins a list. */
@Composable
internal fun cityNames(cities: List<CityPack>): String {
    // The UI's locale, not the phone's: a Turkish phone shows the English UI, and "Wien ve Graz" in it.
    val locale = rememberUiLocale()
    val language = uiLanguageCode()
    return remember(cities, locale, language) {
        ListFormatter.getInstance(locale).format(cities.map { it.name(listOf(language)) })
    }
}

/** The UI language first, then the pack's own languages and English. */
@Composable
private fun uiLanguages(pack: CityPack): List<String> {
    val language = uiLanguageCode()
    return remember(pack, language) { (listOf(language) + pack.languages + ENGLISH).distinct() }
}

private fun Map<String, String>.inLanguage(languages: List<String>): String =
    languages.firstNotNullOfOrNull { this[it] } ?: values.firstOrNull().orEmpty()

@get:StringRes
private val Appearance.label: Int
    get() = when (this) {
        Appearance.Light -> R.string.settings_appearance_light
        Appearance.Dark -> R.string.settings_appearance_dark
        Appearance.Grey -> R.string.settings_appearance_grey
    }

@get:StringRes
private val LauncherIcon.label: Int
    get() = when (this) {
        LauncherIcon.HandDrawn -> R.string.settings_icon_hand_drawn
        LauncherIcon.Material -> R.string.settings_icon_material
    }

internal val PageMargin = 24.dp
internal val SectionGap = 20.dp
private val RowMinHeight = 56.dp

/** The height of the back button, which a one-line title is centred on. */
private val TitleRowHeight = 48.dp
private val ChoicePadding = 16.dp
private const val CHOICE_SEED = 41

/** The first wobble of the language rings and of the category switches; each row has its own. */
private const val RADIO_SEED = 61
private const val SWITCH_SEED = 81

/** How many lines a page title may take before it ends in an ellipsis. */
private const val TITLE_LINES = 3

private const val PAGE_FADE_IN_MS = 220
private const val PAGE_FADE_OUT_MS = 160
private const val ENGLISH = "en"

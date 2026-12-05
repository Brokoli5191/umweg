package app.brokoli5191.umweg.core.design.stop

import android.content.res.Resources
import android.icu.text.ListFormatter
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.brokoli5191.umweg.core.design.R
import app.brokoli5191.umweg.core.design.component.WebPicture
import app.brokoli5191.umweg.core.design.component.rememberLinkOpener
import app.brokoli5191.umweg.core.design.glyph.Glyph
import app.brokoli5191.umweg.core.design.glyph.GlyphIcon
import app.brokoli5191.umweg.core.design.text.HandTitle
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import app.brokoli5191.umweg.core.wander.poi.Attribution
import app.brokoli5191.umweg.core.wander.poi.Poi
import app.brokoli5191.umweg.core.wander.poi.SourceKind
import java.util.Locale

/**
 * The detail sheet of a stop (flow B in docs/SPEC.md): a paper sheet with a 28 dp top radius
 * and an ink hairline instead of a shadow.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StopSheet(stop: Poi, onDismiss: () -> Unit) {
    val colors = UmwegTheme.colors
    val shape = RoundedCornerShape(topStart = SheetRadius, topEnd = SheetRadius)
    // The hairline is drawn inside the sheet: the sheet's own modifier sits outside its offset,
    // so a border there is drawn from the top of the screen, not around the sheet. No window
    // insets on the content; the border holds the navigation bar's padding, so its bottom edge is
    // the screen's. The top inset goes on the sheet's modifier instead: it lowers the highest the
    // sheet can rise, so a tall sheet stops below the status bar rather than under it.
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top)),
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = shape,
        containerColor = colors.paperRaised,
        contentColor = colors.ink,
        tonalElevation = 0.dp,
        dragHandle = null,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
    ) {
        Column(Modifier.fillMaxWidth().border(1.dp, colors.hairline, shape)) {
            BottomSheetDefaults.DragHandle(Modifier.align(Alignment.CenterHorizontally))
            StopDetails(stop, Modifier.navigationBarsPadding())
        }
    }
}

/**
 * What the sheet shows: category glyph and label, a handwritten title, the picture (once its
 * license is known), the extract (for a bundle, the names of its members), and a line per source with its license, each linked.
 */
@Composable
fun StopDetails(stop: Poi, modifier: Modifier = Modifier) {
    val colors = UmwegTheme.colors
    val category = stringResource(stop.category.label)
    Column(
        modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            GlyphIcon(stop.category.glyph, contentDescription = null)
            Spacer(Modifier.width(10.dp))
            // A place without a name is titled by its category: no need to say it twice.
            if (stop.hasOwnTitle) {
                Text(category, style = MaterialTheme.typography.bodyMedium, color = colors.inkMuted)
            }
        }
        val title = stop.title()
        HandTitle(title, style = MaterialTheme.typography.headlineSmall)
        val image = stop.image?.takeIf { it.license != null }
        if (image != null) {
            val description = stringResource(R.string.stop_picture_of, title)
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(PictureRatio)
                    .clip(PictureShape)
                    .background(colors.paper),
            ) {
                if (!LocalInspectionMode.current) {
                    WebPicture(image.url, contentDescription = description, modifier = Modifier.matchParentSize(), contentScale = ContentScale.Crop)
                }
            }
        }
        stop.text?.let { Text(it.value, style = MaterialTheme.typography.bodyLarge) }
        stop.memberNames(uiListLocale(LocalConfiguration.current.locales[0], stringResource(R.string.ui_language)), LocalContext.current.resources)?.let {
            Text(it, style = MaterialTheme.typography.bodyLarge)
        }
        Spacer(Modifier.height(4.dp))
        Column {
            SourceLine(sourceLine(stop.attribution, from = true), stop.attribution.link)
            stop.attribution.notice?.let { SourceLine(it, link = null) }
            stop.text?.credit?.let { credit ->
                SourceLine(stringResource(R.string.stop_text_from, sourceLine(credit, from = false)), credit.link)
            }
            if (image != null) {
                val author = image.credit?.let { stringResource(R.string.stop_picture_by, it) } ?: stringResource(R.string.stop_picture)
                SourceLine(stringResource(R.string.stop_source_license, author, image.license.orEmpty().unbreakable()), image.page)
            }
        }
    }
}

/** The most names of a bundle's members the sheet lists; the rest is counted. */
internal const val MAX_NAMES = 8

/**
 * The names of a bundle's members, written as a list for [locale] ("Anna Roth, Karl Roth and
 * 3 more"): at most [MAX_NAMES], then how many more there are, those without a name among them.
 * Null for a place that is no bundle, and for one whose members have no names.
 */
internal fun Poi.memberNames(locale: Locale, resources: Resources): String? {
    if (!isBundle) return null
    val names = members.mapNotNull { it.name?.takeIf(String::isNotBlank) }.take(MAX_NAMES)
    if (names.isEmpty()) return null
    val more = members.size - names.size
    val items = if (more > 0) names + resources.getQuantityString(R.plurals.stop_members_more, more, more) else names
    return ListFormatter.getInstance(locale).format(items)
}

/**
 * The locale to write a list of names in: the language the UI is shown in ([uiLanguage], from the
 * `ui_language` resource), not the phone's, which can lack a translation. The region of the
 * [configured] locale is kept when its language is the same.
 */
internal fun uiListLocale(configured: Locale, uiLanguage: String): Locale =
    if (configured.language == uiLanguage) configured else Locale.forLanguageTag(uiLanguage)

/** A license name that stays on one line: no-break spaces and hyphens ("CC BY-SA 4.0"). */
internal fun String.unbreakable(): String = replace(' ', '\u00A0').replace('-', '\u2011')

/** "from Wikipedia · CC BY-SA 4.0", or with [from] false just "Wikipedia · CC BY-SA 4.0". */
@Composable
private fun sourceLine(attribution: Attribution, from: Boolean): String {
    val name = when (attribution.source) {
        SourceKind.Wikipedia -> stringResource(R.string.source_wikipedia)
        SourceKind.OpenStreetMap -> stringResource(R.string.source_openstreetmap)
        SourceKind.CityData -> attribution.name.orEmpty()
        SourceKind.Curated -> return stringResource(R.string.stop_picked, stringResource(R.string.app_name))
    }
    val source = when {
        !from -> name
        attribution.source == SourceKind.Wikipedia -> stringResource(R.string.stop_from_wikipedia)
        attribution.source == SourceKind.OpenStreetMap -> stringResource(R.string.stop_from_openstreetmap)
        else -> stringResource(R.string.stop_from_dataset, name)
    }
    return attribution.license?.let { stringResource(R.string.stop_source_license, source, it.unbreakable()) } ?: source
}

/** A source line; one with a [link] is a 48 dp row that opens it. */
@Composable
private fun SourceLine(text: String, link: String?) {
    val colors = UmwegTheme.colors
    if (link == null) {
        Text(text, Modifier.padding(vertical = 4.dp), style = MaterialTheme.typography.labelMedium, color = colors.inkMuted)
        return
    }
    val open = rememberLinkOpener()
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = LinkMinHeight)
            .clickable(onClickLabel = stringResource(R.string.link_open), role = Role.Button) { open(link) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = colors.pen)
        Spacer(Modifier.width(8.dp))
        GlyphIcon(Glyph.UiExternalLink, contentDescription = null, tint = colors.inkMuted, size = LinkGlyphSize)
    }
}

private val SheetRadius = 28.dp
private val LinkMinHeight = 48.dp
private val LinkGlyphSize = 18.dp
private val PictureShape = RoundedCornerShape(16.dp)
private const val PictureRatio = 3f / 2f

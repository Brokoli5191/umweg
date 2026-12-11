package app.brokoli5191.umweg.core.design.stop

import android.content.res.Resources
import android.icu.text.ListFormatter
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.union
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
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.brokoli5191.umweg.core.design.R
import app.brokoli5191.umweg.core.design.component.LinkKind
import app.brokoli5191.umweg.core.design.component.SkeletonBlock
import app.brokoli5191.umweg.core.design.component.SkeletonLine
import app.brokoli5191.umweg.core.design.component.WebPicture
import app.brokoli5191.umweg.core.design.component.linkClickLabel
import app.brokoli5191.umweg.core.design.component.rememberLinkOpener
import app.brokoli5191.umweg.core.design.component.rememberSkeletonShown
import app.brokoli5191.umweg.core.design.component.skeletonStatus
import app.brokoli5191.umweg.core.design.glyph.Glyph
import app.brokoli5191.umweg.core.design.glyph.GlyphIcon
import app.brokoli5191.umweg.core.design.text.DataText
import app.brokoli5191.umweg.core.design.text.HandTitle
import app.brokoli5191.umweg.core.design.text.breakableAtHyphens
import app.brokoli5191.umweg.core.design.text.PartsText
import app.brokoli5191.umweg.core.design.text.plainLanguageCode
import app.brokoli5191.umweg.core.design.text.unbreakable
import app.brokoli5191.umweg.core.design.text.uiLanguageCode
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import app.brokoli5191.umweg.core.wander.poi.Attribution
import app.brokoli5191.umweg.core.wander.poi.Poi
import app.brokoli5191.umweg.core.wander.poi.SourceKind
import app.brokoli5191.umweg.core.wander.poi.flowed
import java.util.Locale
import kotlinx.coroutines.launch

/**
 * The detail sheet of a stop (flow B in docs/SPEC.md): a paper sheet with a 28 dp top radius
 * and an ink hairline instead of a shadow. While its details are [loading], skeletons stand
 * where the picture and the text may come (see [StopDetails]).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StopSheet(stop: Poi, onDismiss: () -> Unit, loading: Boolean = false) {
    val colors = UmwegTheme.colors
    val shape = RoundedCornerShape(topStart = SheetRadius, topEnd = SheetRadius)
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val hide = {
        scope.launch { state.hide() }.invokeOnCompletion { if (!state.isVisible) onDismiss() }
        Unit
    }
    // The hairline is drawn inside the sheet: the sheet's own modifier sits outside its offset,
    // so a border there is drawn from the top of the screen, not around the sheet. No window
    // insets on the content; the content holds the navigation bar's padding (and the keyboard's),
    // so its bottom edge is the screen's. The top inset goes on the sheet's modifier instead: it
    // lowers the highest the sheet can rise, so a tall sheet stops below the status bar rather
    // than under it.
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top)),
        sheetState = state,
        shape = shape,
        containerColor = colors.paperRaised,
        contentColor = colors.ink,
        tonalElevation = 0.dp,
        dragHandle = null,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
    ) {
        // A traversal group: the sheet is a window of its own, at whose root Compose takes the
        // left edge for the start of each row, whatever the language; a group it sorts in the
        // sheet's own direction.
        Column(Modifier.fillMaxWidth().topAndSidesBorder(colors.hairline, shape).semantics { isTraversalGroup = true }) {
            // The handle is drawn here, not in the sheet's handle slot, which would give it a
            // click and a dismiss action for screen readers; so it gets them here.
            val dismissLabel = stringResource(R.string.stop_dismiss)
            BottomSheetDefaults.DragHandle(
                Modifier
                    .align(Alignment.CenterHorizontally)
                    .semantics(mergeDescendants = true) {
                        dismiss(dismissLabel) {
                            hide()
                            true
                        }
                    }
                    .clickable(onClickLabel = dismissLabel) { hide() },
            )
            StopDetails(stop, Modifier.windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime)), loading)
        }
    }
}

/**
 * A hairline around the top and the sides of the content, as [Modifier.border] draws it: inside
 * the bounds, half a stroke in. The outline reaches below the content, so the bottom edge is
 * never drawn: while a back swipe shrinks the sheet, its surface clips the content short of that
 * edge, which would otherwise show as a line rising into the sheet.
 */
private fun Modifier.topAndSidesBorder(color: Color, shape: Shape): Modifier = drawWithContent {
    drawContent()
    val stroke = 1.dp.toPx()
    val outline = shape.createOutline(Size(size.width - stroke, size.height + BorderOvershoot.toPx()), layoutDirection, this)
    translate(stroke / 2, stroke / 2) { drawOutline(outline, color, style = Stroke(stroke)) }
}

/**
 * What the sheet shows: category glyph and label, a handwritten title, the picture (once its
 * license is known), the extract (for a bundle, the names of its members), and a line per source with its license, each linked.
 * While the details are [loading], a stop without a picture or text yet shows skeletons in their
 * places; they go when the load ends, with or without them.
 */
@Composable
fun StopDetails(stop: Poi, modifier: Modifier = Modifier, loading: Boolean = false) {
    val colors = UmwegTheme.colors
    val category = stop.category.displayLabel()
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
        // A picture that fails to load is dropped, and the place looks like one without a picture:
        // no empty box, and no credit for what is not shown.
        var failedUrl by remember(stop.id) { mutableStateOf<String?>(null) }
        val image = stop.image?.takeIf { it.license != null && it.url != failedUrl }
        // A picture that comes in where its skeleton stood keeps one while it loads, so the box
        // does not go blank in between.
        var pictureSkeletonShown by remember(stop.id) { mutableStateOf(false) }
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
                    WebPicture(
                        image.url,
                        contentDescription = description,
                        modifier = Modifier.matchParentSize(),
                        contentScale = ContentScale.Crop,
                        skeletonAtOnce = pictureSkeletonShown,
                        onFailed = { failedUrl = image.url },
                    )
                }
            }
        }
        // Between the picture and the text, which are what the details bring; a bundle's text is
        // the names of its members, which it already has.
        val pictureToCome = image == null && failedUrl == null
        val textToCome = stop.text == null && !stop.isBundle
        if (rememberSkeletonShown(loading && (pictureToCome || textToCome))) {
            val status = stringResource(R.string.stop_loading)
            Column(Modifier.fillMaxWidth().skeletonStatus(status), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (pictureToCome) {
                    SkeletonBlock(Modifier.fillMaxWidth().aspectRatio(PictureRatio), PictureShape)
                    SideEffect { pictureSkeletonShown = true }
                }
                if (textToCome) {
                    val style = MaterialTheme.typography.bodyLarge
                    Column {
                        SkeletonLine(style, 1f)
                        SkeletonLine(style, 0.92f)
                        SkeletonLine(style, 0.55f)
                    }
                }
            }
        }
        // The description hyphenates by the language it is written in, which is not always the UI's.
        // Its paragraphs stand at their own start, where their lines begin, whatever the layout's direction.
        stop.text?.flowed()?.let { text ->
            val style = MaterialTheme.typography.bodyLarge.copy(textAlign = TextAlign.Start)
            val language = text.language?.takeIf(String::isNotBlank)?.let(::LocaleList)
            // The style's locale list sets the hyphenation; the span tells a screen reader which voice to use.
            if (language == null) {
                DataText(text.value, Modifier.fillMaxWidth(), style = style)
            } else {
                DataText(buildAnnotatedString { withStyle(SpanStyle(localeList = language)) { append(text.value) } }, Modifier.fillMaxWidth(), style = style.copy(localeList = language))
            }
        }
        // Names: no hyphens, they are read as they are.
        stop.memberNames(uiListLocale(LocalConfiguration.current.locales[0], uiLanguageCode()), LocalContext.current.resources)?.let {
            // The zero-width space is for the line breaking only; a screen reader gets the name as it is.
            DataText(
                it.breakableAtHyphens(),
                modifier = Modifier.clearAndSetSemantics { text = AnnotatedString(it) },
                style = MaterialTheme.typography.bodyLarge.copy(hyphens = Hyphens.None),
            )
        }
        Spacer(Modifier.height(4.dp))
        Column {
            SourceLine(sourceLine(stop.attribution, from = true), stop.attribution.link)
            stop.attribution.notice?.let { SourceLine(listOf(it), link = null) }
            stop.text?.credit?.let { credit ->
                val parts = sourceLine(credit, from = false)
                SourceLine(listOf(stringResource(R.string.stop_text_from, parts.first())) + parts.drop(1), credit.link)
            }
            if (image != null) {
                val author = image.credit?.let { stringResource(R.string.stop_picture_by, it) } ?: stringResource(R.string.stop_picture)
                SourceLine(listOfNotNull(author, image.license?.unbreakable()), image.page)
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
internal fun uiListLocale(configured: Locale, uiLanguage: String): Locale {
    val language = plainLanguageCode(uiLanguage)
    return if (configured.language == language) configured else Locale.forLanguageTag(language)
}

/** The parts of "from Wikipedia · CC BY-SA 4.0", or with [from] false of "Wikipedia · CC BY-SA 4.0". */
@Composable
private fun sourceLine(attribution: Attribution, from: Boolean): List<String> {
    val name = when (attribution.source) {
        SourceKind.Wikipedia -> stringResource(R.string.source_wikipedia)
        SourceKind.OpenStreetMap -> stringResource(R.string.source_openstreetmap)
        SourceKind.CityData -> attribution.name.orEmpty()
        SourceKind.Curated -> return listOf(stringResource(R.string.stop_picked, stringResource(R.string.app_name)))
    }
    val source = when {
        !from -> name
        attribution.source == SourceKind.Wikipedia -> stringResource(R.string.stop_from_wikipedia)
        attribution.source == SourceKind.OpenStreetMap -> stringResource(R.string.stop_from_openstreetmap)
        else -> stringResource(R.string.stop_from_dataset, name)
    }
    return listOfNotNull(source, attribution.license?.unbreakable())
}

/**
 * A source line made of [parts] (a source, its license), set as blocks where they do not fit on
 * one line; one with a [link] is a 48 dp row that opens the page at the source in the browser.
 */
@Composable
internal fun SourceLine(parts: List<String>, link: String?) {
    val colors = UmwegTheme.colors
    if (link == null) {
        PartsText(parts, MaterialTheme.typography.labelMedium, colors.inkMuted, Modifier.padding(vertical = 4.dp))
        return
    }
    val open = rememberLinkOpener()
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = LinkMinHeight)
            .clickable(onClickLabel = linkClickLabel(LinkKind.Page), role = Role.Button) { open(link) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PartsText(parts, MaterialTheme.typography.labelMedium, colors.pen, Modifier.weight(1f).padding(vertical = 4.dp))
        Spacer(Modifier.width(8.dp))
        GlyphIcon(Glyph.UiExternalLink, contentDescription = null, tint = colors.inkMuted, size = LinkGlyphSize)
    }
}

private val SheetRadius = 28.dp
private val BorderOvershoot = 16.dp
private val LinkMinHeight = 48.dp
private val LinkGlyphSize = 18.dp
private val PictureShape = RoundedCornerShape(16.dp)
private const val PictureRatio = 3f / 2f

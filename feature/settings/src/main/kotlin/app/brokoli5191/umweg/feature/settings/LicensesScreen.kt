package app.brokoli5191.umweg.feature.settings

import android.icu.text.ListFormatter
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.brokoli5191.umweg.core.design.component.LinkKind
import app.brokoli5191.umweg.core.design.text.rememberUiLocale
import app.brokoli5191.umweg.core.design.theme.SystemSans
import app.brokoli5191.umweg.core.design.theme.UmwegTheme

/**
 * The open-source licenses: each license with the number of parts of the app under it, and the
 * open-source parts of Google Play services. Empty while they are read.
 */
@Composable
fun LicensesScreen(licenses: List<LicenseNotice>?, onOpen: (LicenseNotice) -> Unit, onBack: () -> Unit, modifier: Modifier = Modifier) {
    SettingsPageLayout(stringResource(R.string.settings_licenses), onBack, modifier) {
        Spacer(Modifier.height(8.dp))
        for (notice in licenses.orEmpty()) {
            PageLink(
                title = noticeName(notice),
                detail = pluralStringResource(R.plurals.licenses_parts, notice.parts.size, notice.parts.size),
                onClick = { onOpen(notice) },
            )
        }
    }
}

/**
 * A license: the parts of the app under it, then its text, or a link to it where the app ships
 * none. The longest text, MapLibre's with the notices of the code it is built on, runs to 80 KB,
 * so the page lays out a paragraph at a time. Empty while the licenses are read.
 */
@Composable
fun LicenseScreen(notice: LicenseNotice?, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val locale = rememberUiLocale()
    val plainParts = remember(notice, locale) { notice?.let { ListFormatter.getInstance(locale).format(it.parts) }.orEmpty() }
    val parts = remember(notice, locale) { notice?.let { ListFormatter.getInstance(locale).format(it.parts.map(String::breakable)) }.orEmpty() }
    val paragraphs = remember(notice, locale) { notice?.let { shownParagraphs(it, ListFormatter.getInstance(locale)) }.orEmpty() }
    val title = notice?.let { noticeName(it) } ?: stringResource(R.string.settings_licenses)
    val bottom = WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom).asPaddingValues().calculateBottomPadding()
    SettingsPageFrame(title, onBack, modifier, titleLines = Int.MAX_VALUE) {
        LazyColumn(Modifier.fillMaxWidth(), contentPadding = PaddingValues(bottom = bottom + SectionGap)) {
            if (notice == null) return@LazyColumn
            item(key = "parts") {
                Section(R.string.licenses_parts_title) {
                    Text(
                        parts,
                        // The names carry break points; screen readers get them plain.
                        modifier = Modifier.padding(horizontal = PageMargin).semantics { contentDescription = plainParts },
                        style = MaterialTheme.typography.bodyMedium,
                        color = UmwegTheme.colors.inkMuted,
                    )
                }
            }
            val url = notice.url
            if (notice.texts.isEmpty() && url != null) {
                item(key = "link") {
                    Spacer(Modifier.height(SectionGap))
                    CreditLine(Credit(stringResource(R.string.licenses_read), detail = listOf(url), link = url, kind = LinkKind.License))
                }
            } else if (notice.texts.isNotEmpty()) {
                item(key = "text") { Section(R.string.licenses_text_title) {} }
                items(paragraphs, contentType = { it.javaClass }) { LicenseParagraphText(it) }
            }
        }
    }
}

/** The notice's texts one after the other, each under the parts it is for, a rule between them. */
private fun shownParagraphs(notice: LicenseNotice, lists: ListFormatter): List<LicenseParagraph> = buildList {
    notice.texts.forEachIndexed { index, text ->
        if (index > 0) add(LicenseParagraph.Rule)
        if (text.parts.isNotEmpty()) add(LicenseParagraph.Heading(lists.format(text.parts)))
        addAll(text.paragraphs)
    }
}

@Composable
private fun noticeName(notice: LicenseNotice): String = when (notice.kind) {
    NoticeKind.License -> notice.name
    NoticeKind.PlayServicesParts -> stringResource(R.string.licenses_play_services)
}

/**
 * A paragraph of a license. The headings are in the hand font, as written (they name parts and
 * licenses, they are no titles of the app's); the license's own text is in the system sans
 * ([SystemSans.licenseText]): long legal text, to be read through (docs/SPEC.md, section 2).
 */
@Composable
private fun LicenseParagraphText(paragraph: LicenseParagraph) {
    val colors = UmwegTheme.colors
    when (paragraph) {
        is LicenseParagraph.Heading -> Text(
            paragraph.text.breakable(),
            modifier = Modifier
                .padding(start = PageMargin, end = PageMargin, top = 16.dp, bottom = 4.dp)
                .semantics {
                    heading()
                    contentDescription = paragraph.text
                },
            style = MaterialTheme.typography.titleSmall,
            color = colors.ink,
        )
        is LicenseParagraph.Body -> Text(
            paragraph.text,
            // As wide as the page: a paragraph of one line stands at its own start too.
            modifier = Modifier.fillMaxWidth().padding(horizontal = PageMargin, vertical = 6.dp),
            style = SystemSans.licenseText,
            color = colors.ink,
        )
        LicenseParagraph.Rule -> HorizontalDivider(Modifier.padding(horizontal = PageMargin, vertical = 16.dp), color = colors.rule)
    }
}

/**
 * A part's name with a break allowed after each "." and ":" (a zero-width space), so a long name
 * such as "androidx.customview:poolingcontainer" wraps there and not inside a word.
 */
internal fun String.breakable(): String = replace(".", ".\u200B").replace(":", ":\u200B")

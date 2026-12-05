package app.brokoli5191.umweg.core.design.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import app.brokoli5191.umweg.core.design.R

/** What a link row opens, which its click label says to a screen reader. */
enum class LinkKind {
    /** A page at a source or a site. */
    Page,

    /** The text of a license. */
    License,
}

/** "open in browser" or "open the license": what a screen reader says a double tap on the row does. */
@Composable
fun linkClickLabel(kind: LinkKind): String = stringResource(
    when (kind) {
        LinkKind.Page -> R.string.link_open_page
        LinkKind.License -> R.string.link_open_license
    },
)

/**
 * Opens a web page with whatever the device opens links with. Where nothing can, the tap does
 * nothing: Compose's handler throws then, and a source line must not end the app.
 */
@Composable
fun rememberLinkOpener(): (String) -> Unit {
    val handler = LocalUriHandler.current
    return remember(handler) {
        { url ->
            try {
                handler.openUri(url)
            } catch (_: IllegalArgumentException) {
                // No browser on the device.
            }
        }
    }
}

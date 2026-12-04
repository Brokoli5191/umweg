package app.brokoli5191.umweg.core.design.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalUriHandler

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

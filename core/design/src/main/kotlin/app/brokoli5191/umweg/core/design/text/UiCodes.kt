package app.brokoli5191.umweg.core.design.text

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import app.brokoli5191.umweg.core.design.R

private val LanguageCode = Regex("[a-z]{2,3}")
private val ScriptCode = Regex("[A-Z][a-z]{3}")

/**
 * [value] if it is a plain language code (2 or 3 lowercase letters), else "en". Debug builds
 * have the pseudo-locales en-XA and ar-XB, where AAPT garbles the `ui_language` resource too
 * ("[éñ one]", "en" in bidi marks); such a code would reach the routing and search services.
 */
fun plainLanguageCode(value: String): String = value.trim().takeIf(LanguageCode::matches) ?: "en"

/** [value] if it is a plain script code (4 letters, the first upper case), else "Latn". See [plainLanguageCode]. */
fun plainScriptCode(value: String): String = value.trim().takeIf(ScriptCode::matches) ?: "Latn"

/** The `ui_language` resource as a plain language code. */
@Composable
fun uiLanguageCode(): String = plainLanguageCode(stringResource(R.string.ui_language))

/** The `ui_script` resource as a plain script code. */
@Composable
fun uiScriptCode(): String = plainScriptCode(stringResource(R.string.ui_script))

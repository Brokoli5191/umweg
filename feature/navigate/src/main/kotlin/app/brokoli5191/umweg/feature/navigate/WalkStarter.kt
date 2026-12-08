package app.brokoli5191.umweg.feature.navigate

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.border
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import app.brokoli5191.umweg.core.data.location.LocationReadiness
import app.brokoli5191.umweg.core.data.walk.Walk
import app.brokoli5191.umweg.core.design.component.InkButton
import app.brokoli5191.umweg.core.design.theme.Palette
import app.brokoli5191.umweg.core.design.theme.UmwegTheme

/**
 * Sets off on a walk once it may (docs/SPEC.md, section 6): the foreground service follows the
 * walker by the precise location, so that is asked for first; on the very first walk,
 * notifications are asked for too, after a line on what for. Without the precise location, with
 * the phone's Location switched off or without working Google Play services, the walk does not
 * start, and a line says why.
 *
 * @return what the start button calls with the planned walk.
 */
@Composable
fun rememberWalkStarter(navigation: NavigationSession): (Walk) -> Unit {
    val context = LocalContext.current
    val currentNavigation by rememberUpdatedState(navigation)
    // The walk waiting for an answer lives in the session, not here: the permission dialog
    // outlives a recreation of the activity (rotation), and its answer then comes to a new screen.
    var dialog by rememberSaveable { mutableStateOf<StartDialog?>(null) }

    // After process death the saved dialog comes back but the walk it was for does not: don't
    // draw it, not even for a frame, and drop the saved value.
    val shown = dialog.takeUnless { it == StartDialog.Notifications && currentNavigation.pendingStart == null }
    LaunchedEffect(Unit) {
        if (dialog != shown) dialog = shown
    }

    // Location may have been switched off while the notifications question was open: look again.
    fun go(walk: Walk) {
        val refusal = currentNavigation.readiness().refusal()
        if (refusal != null) {
            currentNavigation.pendingStart = null
            dialog = refusal
            return
        }
        currentNavigation.pendingStart = null
        currentNavigation.start(walk)
        // The arrival and the places of the last walk do not belong under this one.
        NavigationNotifications.cancelAlong(context)
        NavigationService.start(context)
    }

    fun afterLocation(walk: Walk) {
        val refusal = currentNavigation.readiness().refusal()
        if (refusal != null) {
            currentNavigation.pendingStart = null
            dialog = refusal
        } else if (context.shouldAskForNotifications()) {
            currentNavigation.pendingStart = walk
            dialog = StartDialog.Notifications
        } else {
            go(walk)
        }
    }

    // A second request while one is open is answered by the system at once, with nothing, and the
    // walk is decided on that empty answer before the real one comes. So a tap while a request is
    // open does nothing. Not saved: after a recreation the answer still comes, to the new
    // callback, which clears it.
    var notificationsOpen by remember { mutableStateOf(false) }
    var locationOpen by remember { mutableStateOf(false) }

    // Allowed or not, the walk goes ahead; without the permission its notifications stay away.
    val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        notificationsOpen = false
        currentNavigation.pendingStart?.let(::go)
    }
    val location = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { answers ->
        locationOpen = false
        val walk = currentNavigation.pendingStart ?: return@rememberLauncherForActivityResult
        if (answers[Manifest.permission.ACCESS_FINE_LOCATION] == true) {
            afterLocation(walk)
        } else {
            currentNavigation.pendingStart = null
            dialog = StartDialog.NoPreciseLocation
        }
    }

    when (shown) {
        StartDialog.Notifications -> StartDialogBox(
            text = R.string.nav_ask_notifications,
            confirm = R.string.nav_continue,
            onConfirm = {
                dialog = null
                context.markNotificationsAsked()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    if (!notificationsOpen) {
                        notificationsOpen = true
                        try {
                            notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } catch (e: RuntimeException) {
                            notificationsOpen = false
                            throw e
                        }
                    }
                } else {
                    currentNavigation.pendingStart?.let(::go)
                }
            },
            dismiss = R.string.nav_not_now,
            onDismiss = {
                dialog = null
                context.markNotificationsAsked()
                currentNavigation.pendingStart?.let(::go)
            },
            onCancel = {
                dialog = null
                currentNavigation.pendingStart = null
            },
        )
        StartDialog.NoPreciseLocation -> StartDialogBox(
            text = R.string.nav_needs_precise_location,
            confirm = R.string.nav_open_settings,
            onConfirm = {
                dialog = null
                context.openAppSettings()
            },
            dismiss = R.string.nav_not_now,
            onDismiss = { dialog = null },
            onCancel = { dialog = null },
            isError = true,
        )
        StartDialog.LocationOff -> StartDialogBox(
            text = R.string.nav_needs_location_on,
            confirm = R.string.nav_open_settings,
            onConfirm = {
                dialog = null
                context.openLocationSettings()
            },
            dismiss = R.string.nav_not_now,
            onDismiss = { dialog = null },
            onCancel = { dialog = null },
            isError = true,
        )
        StartDialog.NoPlayServices -> StartDialogBox(
            text = R.string.nav_needs_play_services,
            confirm = R.string.nav_ok,
            onConfirm = { dialog = null },
            onCancel = { dialog = null },
            isError = true,
        )
        null -> Unit
    }

    return remember {
        { walk: Walk ->
            if (context.hasPreciseLocation()) {
                afterLocation(walk)
            } else if (!locationOpen) {
                currentNavigation.pendingStart = walk
                locationOpen = true
                try {
                    location.launch(LocationPermissions)
                } catch (e: RuntimeException) {
                    locationOpen = false
                    throw e
                }
            }
        }
    }
}

internal enum class StartDialog { Notifications, NoPreciseLocation, LocationOff, NoPlayServices }

/** The dialog that says why a walk cannot start; null when positions can come. */
internal fun LocationReadiness.refusal(): StartDialog? = when (this) {
    LocationReadiness.Ready -> null
    LocationReadiness.LocationOff -> StartDialog.LocationOff
    LocationReadiness.NoPlayServices -> StartDialog.NoPlayServices
}

/**
 * A line and one or two ink buttons on raised paper. Tapping outside cancels. Screen readers read
 * it in its own direction: the dialog's window has a root of its own, laid out left to right in
 * any language, so its content is a traversal group, ordered by the direction it is laid out in.
 *
 * @param isError the line says why the walk cannot start: a failure, in red ink (docs/SPEC.md,
 *   section 2). A question is in ink.
 */
@Composable
private fun StartDialogBox(
    @StringRes text: Int,
    @StringRes confirm: Int,
    onConfirm: () -> Unit,
    @StringRes dismiss: Int? = null,
    onDismiss: () -> Unit = {},
    onCancel: () -> Unit,
    isError: Boolean = false,
) {
    val colors = UmwegTheme.colors
    val shape = MaterialTheme.shapes.extraLarge
    AlertDialog(
        onDismissRequest = onCancel,
        confirmButton = { InkButton(stringResource(confirm), onClick = onConfirm, seed = CONFIRM_SEED) },
        dismissButton = if (dismiss != null) {
            { InkButton(stringResource(dismiss), onClick = onDismiss, seed = DISMISS_SEED) }
        } else {
            null
        },
        // The dialog does not scroll its text: at a large font on a small phone it would be cut.
        text = { Text(stringResource(text), Modifier.verticalScroll(rememberScrollState()), style = MaterialTheme.typography.bodyLarge) },
        modifier = Modifier.border(1.dp, colors.hairline, shape).semantics { isTraversalGroup = true },
        shape = shape,
        containerColor = colors.paperRaised,
        textContentColor = if (isError) colors.error else colors.ink,
        tonalElevation = 0.dp,
    )
}

private val LocationPermissions = arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)

private fun Context.hasPreciseLocation(): Boolean =
    ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

/** Only on the first walk, and only where notifications need asking for (Android 13 on). */
private fun Context.shouldAskForNotifications(): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED &&
        !preferences().getBoolean(NOTIFICATIONS_ASKED, false)

private fun Context.markNotificationsAsked() = preferences().edit { putBoolean(NOTIFICATIONS_ASKED, true) }

private fun Context.preferences() = getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)

/** The app's page in the system settings, where a permission denied for good can be allowed. */
private fun Context.openAppSettings() {
    try {
        startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
    } catch (_: ActivityNotFoundException) {
        // No settings app to open; the dialog has said what is wrong.
    }
}

/** The system's Location switch. */
private fun Context.openLocationSettings() {
    try {
        startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
    } catch (_: ActivityNotFoundException) {
        // No settings app to open; the dialog has said what is wrong.
    }
}

private const val PREFERENCES = "navigation"
private const val NOTIFICATIONS_ASKED = "notifications_asked"
private const val CONFIRM_SEED = 31
private const val DISMISS_SEED = 37

@Preview(name = "ask for notifications, paper", showBackground = true)
@Composable
private fun AskNotificationsPaperPreview() = UmwegTheme(Palette.Light) {
    StartDialogBox(R.string.nav_ask_notifications, R.string.nav_continue, {}, R.string.nav_not_now, {}, {})
}

@Preview(name = "ask for notifications, night, de", showBackground = true, locale = "de", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun AskNotificationsNightPreview() = UmwegTheme(Palette.Dark) {
    StartDialogBox(R.string.nav_ask_notifications, R.string.nav_continue, {}, R.string.nav_not_now, {}, {})
}

@Preview(name = "no precise location, paper, de", showBackground = true, locale = "de")
@Composable
private fun NoPreciseLocationPaperPreview() = UmwegTheme(Palette.Light) {
    StartDialogBox(R.string.nav_needs_precise_location, R.string.nav_open_settings, {}, R.string.nav_not_now, {}, {}, isError = true)
}

@Preview(name = "no precise location, night, rtl", showBackground = true, locale = "ar", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun NoPreciseLocationNightPreview() = UmwegTheme(Palette.Dark) {
    StartDialogBox(R.string.nav_needs_precise_location, R.string.nav_open_settings, {}, R.string.nav_not_now, {}, {}, isError = true)
}

@Preview(name = "ask for notifications, pseudo en-XA", showBackground = true, locale = "en-rXA")
@Composable
private fun AskNotificationsPseudoPreview() = UmwegTheme(Palette.Light) {
    StartDialogBox(R.string.nav_ask_notifications, R.string.nav_continue, {}, R.string.nav_not_now, {}, {})
}

@Preview(name = "no precise location, pseudo ar-XB", showBackground = true, locale = "ar-rXB")
@Composable
private fun NoPreciseLocationPseudoRtlPreview() = UmwegTheme(Palette.Light) {
    StartDialogBox(R.string.nav_needs_precise_location, R.string.nav_open_settings, {}, R.string.nav_not_now, {}, {}, isError = true)
}

@Preview(name = "location off, paper", showBackground = true)
@Composable
private fun LocationOffPaperPreview() = UmwegTheme(Palette.Light) {
    StartDialogBox(R.string.nav_needs_location_on, R.string.nav_open_settings, {}, R.string.nav_not_now, {}, {}, isError = true)
}

@Preview(name = "location off, night, de", showBackground = true, locale = "de", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun LocationOffNightPreview() = UmwegTheme(Palette.Dark) {
    StartDialogBox(R.string.nav_needs_location_on, R.string.nav_open_settings, {}, R.string.nav_not_now, {}, {}, isError = true)
}

@Preview(name = "no Play services, paper", showBackground = true)
@Composable
private fun NoPlayServicesPaperPreview() = UmwegTheme(Palette.Light) {
    StartDialogBox(R.string.nav_needs_play_services, R.string.nav_ok, {}, onCancel = {}, isError = true)
}

@Preview(name = "no Play services, night, de", showBackground = true, locale = "de", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun NoPlayServicesNightPreview() = UmwegTheme(Palette.Dark) {
    StartDialogBox(R.string.nav_needs_play_services, R.string.nav_ok, {}, onCancel = {}, isError = true)
}

@Preview(name = "ask for notifications, grey", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun AskNotificationsGreyPreview() = UmwegTheme(Palette.Grey) {
    StartDialogBox(R.string.nav_ask_notifications, R.string.nav_continue, {}, R.string.nav_not_now, {}, {})
}

@Preview(name = "no precise location, grey, de", showBackground = true, locale = "de", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun NoPreciseLocationGreyPreview() = UmwegTheme(Palette.Grey) {
    StartDialogBox(R.string.nav_needs_precise_location, R.string.nav_open_settings, {}, R.string.nav_not_now, {}, {}, isError = true)
}

@Preview(name = "location off, grey", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun LocationOffGreyPreview() = UmwegTheme(Palette.Grey) {
    StartDialogBox(R.string.nav_needs_location_on, R.string.nav_open_settings, {}, R.string.nav_not_now, {}, {}, isError = true)
}

@Preview(name = "no Play services, grey, rtl", showBackground = true, locale = "ar", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun NoPlayServicesGreyPreview() = UmwegTheme(Palette.Grey) {
    StartDialogBox(R.string.nav_needs_play_services, R.string.nav_ok, {}, onCancel = {}, isError = true)
}

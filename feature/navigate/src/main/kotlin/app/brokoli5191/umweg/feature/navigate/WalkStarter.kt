package app.brokoli5191.umweg.feature.navigate

import android.Manifest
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
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import app.brokoli5191.umweg.core.data.walk.Walk
import app.brokoli5191.umweg.core.design.component.InkButton
import app.brokoli5191.umweg.core.design.theme.UmwegTheme

/**
 * Sets off on a walk once it may (docs/SPEC.md, section 6): the foreground service follows the
 * walker by the precise location, so that is asked for first; on the very first walk,
 * notifications are asked for too, after a line on what for. Without the precise location the
 * walk does not start, and a line says why.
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

    // After process death the saved dialog comes back but the walk it was for does not: drop it.
    LaunchedEffect(Unit) {
        if (dialog == StartDialog.Notifications && currentNavigation.pendingStart == null) dialog = null
    }

    fun go(walk: Walk) {
        currentNavigation.pendingStart = null
        currentNavigation.start(walk)
        NavigationService.start(context)
    }

    fun afterLocation(walk: Walk) {
        if (context.shouldAskForNotifications()) {
            currentNavigation.pendingStart = walk
            dialog = StartDialog.Notifications
        } else {
            go(walk)
        }
    }

    // Allowed or not, the walk goes ahead; without the permission its notifications stay away.
    val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { currentNavigation.pendingStart?.let(::go) }
    val location = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { answers ->
        val walk = currentNavigation.pendingStart ?: return@rememberLauncherForActivityResult
        if (answers[Manifest.permission.ACCESS_FINE_LOCATION] == true) {
            afterLocation(walk)
        } else {
            currentNavigation.pendingStart = null
            dialog = StartDialog.NoPreciseLocation
        }
    }

    when (dialog) {
        StartDialog.Notifications -> StartDialogBox(
            text = R.string.nav_ask_notifications,
            confirm = R.string.nav_continue,
            onConfirm = {
                dialog = null
                context.markNotificationsAsked()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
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
        )
        null -> Unit
    }

    return remember {
        { walk: Walk ->
            if (context.hasPreciseLocation()) {
                afterLocation(walk)
            } else {
                currentNavigation.pendingStart = walk
                location.launch(LocationPermissions)
            }
        }
    }
}

private enum class StartDialog { Notifications, NoPreciseLocation }

/** A line and two ink buttons on raised paper. Tapping outside cancels. */
@Composable
private fun StartDialogBox(
    @StringRes text: Int,
    @StringRes confirm: Int,
    onConfirm: () -> Unit,
    @StringRes dismiss: Int,
    onDismiss: () -> Unit,
    onCancel: () -> Unit,
) {
    val colors = UmwegTheme.colors
    val shape = MaterialTheme.shapes.extraLarge
    AlertDialog(
        onDismissRequest = onCancel,
        confirmButton = { InkButton(stringResource(confirm), onClick = onConfirm, seed = CONFIRM_SEED) },
        dismissButton = { InkButton(stringResource(dismiss), onClick = onDismiss, seed = DISMISS_SEED) },
        text = { Text(stringResource(text), style = MaterialTheme.typography.bodyLarge) },
        modifier = Modifier.border(1.dp, colors.hairline, shape),
        shape = shape,
        containerColor = colors.paperRaised,
        textContentColor = colors.ink,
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
    startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
}

private const val PREFERENCES = "navigation"
private const val NOTIFICATIONS_ASKED = "notifications_asked"
private const val CONFIRM_SEED = 31
private const val DISMISS_SEED = 37

@Preview(name = "ask for notifications, paper", showBackground = true)
@Composable
private fun AskNotificationsPaperPreview() = UmwegTheme(darkTheme = false) {
    StartDialogBox(R.string.nav_ask_notifications, R.string.nav_continue, {}, R.string.nav_not_now, {}, {})
}

@Preview(name = "ask for notifications, night, de", showBackground = true, locale = "de", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun AskNotificationsNightPreview() = UmwegTheme(darkTheme = true) {
    StartDialogBox(R.string.nav_ask_notifications, R.string.nav_continue, {}, R.string.nav_not_now, {}, {})
}

@Preview(name = "no precise location, paper, de", showBackground = true, locale = "de")
@Composable
private fun NoPreciseLocationPaperPreview() = UmwegTheme(darkTheme = false) {
    StartDialogBox(R.string.nav_needs_precise_location, R.string.nav_open_settings, {}, R.string.nav_not_now, {}, {})
}

@Preview(name = "no precise location, night, rtl", showBackground = true, locale = "ar", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun NoPreciseLocationNightPreview() = UmwegTheme(darkTheme = true) {
    StartDialogBox(R.string.nav_needs_precise_location, R.string.nav_open_settings, {}, R.string.nav_not_now, {}, {})
}

@Preview(name = "ask for notifications, pseudo en-XA", showBackground = true, locale = "en-rXA")
@Composable
private fun AskNotificationsPseudoPreview() = UmwegTheme(darkTheme = false) {
    StartDialogBox(R.string.nav_ask_notifications, R.string.nav_continue, {}, R.string.nav_not_now, {}, {})
}

@Preview(name = "no precise location, pseudo ar-XB", showBackground = true, locale = "ar-rXB")
@Composable
private fun NoPreciseLocationPseudoRtlPreview() = UmwegTheme(darkTheme = false) {
    StartDialogBox(R.string.nav_needs_precise_location, R.string.nav_open_settings, {}, R.string.nav_not_now, {}, {})
}

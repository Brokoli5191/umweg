package app.brokoli5191.umweg.feature.navigate

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.text.TextDirectionHeuristics
import androidx.compose.ui.graphics.toArgb
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import app.brokoli5191.umweg.core.design.format.Formats
import app.brokoli5191.umweg.core.design.format.UnitSystem
import app.brokoli5191.umweg.core.design.format.systemLocale
import app.brokoli5191.umweg.core.design.glyph.Glyph
import app.brokoli5191.umweg.core.design.stop.hasOwnTitle
import app.brokoli5191.umweg.core.design.stop.label
import app.brokoli5191.umweg.core.design.stop.title
import app.brokoli5191.umweg.core.design.theme.LightUmwegColors
import app.brokoli5191.umweg.core.wander.nav.shownOn
import app.brokoli5191.umweg.core.wander.poi.Poi

/**
 * Creates the notification channels, or renames them to the app's language now. The names show
 * in the system's notification settings, so they follow a language change without a walk.
 */
fun NavigationHost.createNotificationChannels(context: Context) = NavigationNotifications(context, this).createChannels()

/**
 * The notifications of a walk (docs/SPEC.md, section 6): the ongoing one of the foreground
 * service with the next maneuver and an end button, and, while no screen of the app is in
 * front, the places passed and the arrival. The small icon is the notification glyph.
 *
 * The ongoing notification updates quietly. An announcement (100 m and 30 m before a
 * maneuver) posts it once more with sound or vibration, as the channel is set: the
 * announcements are text only.
 */
internal class NavigationNotifications(private val context: Context, private val host: NavigationHost) {
    private val manager = NotificationManagerCompat.from(context)

    /** For strings and number formats: [context] in the app's language, which a service does not get by itself. */
    private val texts: Context get() = host.localized(context)

    /** What the ongoing notification said last, so an unchanged one is not posted again. */
    private var shown: List<String?>? = null

    /** Creating a channel that exists updates its name and description. */
    fun createChannels() {
        manager.createNotificationChannelsCompat(
            listOf(
                NotificationChannelCompat.Builder(CHANNEL_WALK, NotificationManagerCompat.IMPORTANCE_DEFAULT)
                    .setName(texts.getString(R.string.nav_channel_walk))
                    .setDescription(texts.getString(R.string.nav_channel_walk_description))
                    .setShowBadge(false)
                    .build(),
                NotificationChannelCompat.Builder(CHANNEL_ALONG, NotificationManagerCompat.IMPORTANCE_DEFAULT)
                    .setName(texts.getString(R.string.nav_channel_along))
                    .setDescription(texts.getString(R.string.nav_channel_along_description))
                    .build(),
            ),
        )
    }

    /** The ongoing notification for [state]; one without a walk says that it waits. */
    fun walk(state: NavigationState.Walking?, alert: Boolean = false): Notification {
        val (title, text, sub) = content(state)
        return NotificationCompat.Builder(context, CHANNEL_WALK)
            .setSmallIcon(Glyph.Notification.drawable)
            .setColor(PEN)
            .setContentTitle(title)
            .setContentText(text)
            .setSubText(sub)
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
            .setSilent(!alert)
            .setOnlyAlertOnce(!alert)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(openApp(stopId = null))
            .addAction(Glyph.UiEnd.drawable, texts.getString(R.string.nav_end), endWalk())
            .build()
    }

    /** Posts the ongoing notification when it says something new, or with [alert], again. */
    fun update(state: NavigationState.Walking, alert: Boolean = false) {
        val content = content(state).toList()
        if (!alert && content == shown) return
        shown = content
        post(WALK_ID, walk(state, alert))
    }

    fun passing(stop: Poi) {
        val category = texts.getString(stop.category.label)
        val notification = NotificationCompat.Builder(context, CHANNEL_ALONG)
            .setSmallIcon(Glyph.Notification.drawable)
            .setColor(PEN)
            .setContentTitle(texts.getString(R.string.nav_passing_notification))
            .setContentText(stop.title(texts.resources))
            .setSubText(category.takeIf { stop.hasOwnTitle })
            .setAutoCancel(true)
            .setTimeoutAfter(PASSING_SHOWN_MS)
            .setContentIntent(openApp(stop.id))
            .build()
        post(PASSING_ID_BASE + (stop.id.hashCode() and PASSING_ID_MASK), notification, tag = PASSING_TAG)
    }

    /** Takes the arrival and the places passed out of the shade: the walk they belong to is over. */
    fun cancelAlong() = cancelAlong(context)

    fun arrived() {
        val notification = NotificationCompat.Builder(context, CHANNEL_ALONG)
            .setSmallIcon(Glyph.Notification.drawable)
            .setColor(PEN)
            .setContentTitle(texts.getString(R.string.nav_arrived_notification))
            .setAutoCancel(true)
            .setContentIntent(openApp(stopId = null))
            .build()
        post(ARRIVED_ID, notification)
    }

    private data class Content(val title: String, val text: String?, val sub: String?) {
        fun toList() = listOf(title, text, sub)
    }

    private fun content(state: NavigationState.Walking?): Content {
        val localized = texts
        val locale = localized.resources.configuration.locales[0]
        val units = UnitSystem.forDevice(locale, systemLocale(context))
        val progress = state?.progress
        val next = if (state == null) null else progress?.shownOn(state.route)
        val sub = progress?.let {
            localized.getString(R.string.nav_notification_left, isolated(Formats.duration(it.remainingSeconds, locale)), isolated(Formats.distance(it.remainingMeters, locale, units)))
        }
        return when {
            state?.rerouting == true -> Content(localized.getString(R.string.nav_rerouting), null, sub)
            next == null -> Content(localized.getString(R.string.nav_waiting), null, sub)
            else -> Content(next.maneuver.instruction, localized.getString(R.string.nav_in, isolated(Formats.distance(next.distanceMeters, locale, units))), sub)
        }
    }

    private fun post(id: Int, notification: Notification, tag: String? = null) {
        val denied = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        if (denied) return
        manager.notify(tag, id, notification)
    }

    private fun openApp(stopId: String?): PendingIntent = PendingIntent.getActivity(
        context,
        stopId?.hashCode() ?: 0,
        host.appIntent(context, stopId),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun endWalk(): PendingIntent = PendingIntent.getService(
        context,
        0,
        Intent(context, NavigationService::class.java).setAction(NavigationService.ACTION_END),
        PendingIntent.FLAG_IMMUTABLE,
    )

    companion object {
        const val WALK_ID = 1
        private const val ARRIVED_ID = 2
        private const val PASSING_ID_BASE = 0x100
        private const val PASSING_ID_MASK = 0xFFFF
        private const val CHANNEL_WALK = "walk"
        private const val CHANNEL_ALONG = "along"

        /** A place passed long ago is no news. */
        private const val PASSING_SHOWN_MS = 15 * 60 * 1_000L

        /** The accent of the notification: the pen. */
        private val PEN = LightUmwegColors.pen.toArgb()

        /** All places passed carry this tag, so that they can be found again, whatever posted them. */
        private const val PASSING_TAG = "passing"

        /**
         * Cancels the arrival and every place passed that is still in the shade. A walk is over (end,
         * "done", the notification's end button) or a new one starts. Needs only [context], so the
         * screen can call it with the service gone; after process death the timeout covers leftovers.
         */
        fun cancelAlong(context: Context) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            manager.cancel(ARRIVED_ID)
            manager.activeNotifications.filter { it.tag == PASSING_TAG }.forEach { manager.cancel(it.tag, it.id) }
        }
    }
}

/**
 * [value], a time or a distance, between a first-strong isolate and its end (U+2068, U+2069), so
 * that it stays whole and reads as it does on its own, whatever the direction of the line it is
 * filled into (docs/TRANSLATING.md, item 5).
 *
 * A value that runs right to left also starts with a right-to-left and a left-to-right mark
 * (U+200F, U+200E) inside. Android 9 to 14, and 15 unless its ICU bidi flag is on, order the runs
 * of a line in AndroidBidi.directions, which, after it turns one right-to-left stretch around,
 * steps over the first run of the next one: a second value would keep its first part, its number
 * or its first word, on the wrong side. The right-to-left mark is that first run and has no
 * width; the left-to-right mark keeps it a run of its own, whatever the value starts with.
 */
internal fun isolated(value: String): String =
    if (TextDirectionHeuristics.FIRSTSTRONG_LTR.isRtl(value, 0, value.length)) "\u2068\u200F\u200E$value\u2069" else "\u2068$value\u2069"

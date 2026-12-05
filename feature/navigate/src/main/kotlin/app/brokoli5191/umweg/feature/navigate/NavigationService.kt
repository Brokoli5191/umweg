package app.brokoli5191.umweg.feature.navigate

import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch

/**
 * The foreground service of type `location` that keeps a walk going with the screen off
 * (docs/SPEC.md, section 6). It owns no state: it shows the [NavigationSession] of the app in
 * its notification and stops when the walk ends.
 */
class NavigationService : LifecycleService() {
    private val host: NavigationHost get() = application as NavigationHost
    private lateinit var notifications: NavigationNotifications
    private var observing = false

    override fun onCreate() {
        super.onCreate()
        notifications = NavigationNotifications(this, host)
        notifications.createChannels()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        val session = host.navigation
        if (intent?.action == ACTION_END) {
            session.end()
            notifications.cancelAlong()
            stop()
            return START_NOT_STICKY
        }
        val walking = session.state.value as? NavigationState.Walking
        // A start asked for with startForegroundService has to be answered with a notification,
        // even when the walk ended in the meantime.
        try {
            ServiceCompat.startForeground(this, NavigationNotifications.WALK_ID, notifications.walk(walking), LOCATION_TYPE)
        } catch (_: SecurityException) {
            // The location permission was withdrawn: the walk goes on while the app is in front.
            stopSelf()
            return START_NOT_STICKY
        } catch (_: IllegalStateException) {
            // Not allowed from the background (ForegroundServiceStartNotAllowedException).
            stopSelf()
            return START_NOT_STICKY
        }
        if (walking == null) {
            stop()
            return START_NOT_STICKY
        }
        // A new walk starts clean: the arrival and the places of the last one are gone.
        notifications.cancelAlong()
        if (!observing) {
            observing = true
            observe(session)
        }
        return START_NOT_STICKY
    }

    private fun observe(session: NavigationSession) {
        lifecycleScope.launch {
            session.state.collect { state ->
                when (state) {
                    is NavigationState.Walking -> notifications.update(state)
                    is NavigationState.Arrived -> {
                        if (!session.uiVisible.value) notifications.arrived()
                        stop()
                    }
                    NavigationState.Idle -> {
                        notifications.cancelAlong()
                        stop()
                    }
                }
            }
        }
        lifecycleScope.launch {
            session.events.collect { event ->
                if (session.uiVisible.value) return@collect
                when (event) {
                    is NavigationEvent.Announce -> (session.state.value as? NavigationState.Walking)?.let { notifications.update(it, alert = true) }
                    is NavigationEvent.Passing -> notifications.passing(event.stop)
                }
            }
        }
    }

    private fun stop() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    companion object {
        internal const val ACTION_END = "app.brokoli5191.umweg.action.END_WALK"

        /** Service types exist from Android 10; before, the manifest's declaration is all there is. */
        private val LOCATION_TYPE = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0

        /** Starts the service for the walk the [NavigationSession] has just started. */
        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, NavigationService::class.java))
        }
    }
}

package app.brokoli5191.umweg

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.brokoli5191.umweg.core.design.map.showMapAttributionAgain
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import app.brokoli5191.umweg.feature.navigate.NavigateRoute
import app.brokoli5191.umweg.feature.navigate.NavigateViewModel
import app.brokoli5191.umweg.feature.navigate.NavigationHost
import app.brokoli5191.umweg.feature.navigate.NavigationState
import app.brokoli5191.umweg.feature.navigate.createNotificationChannels
import app.brokoli5191.umweg.feature.navigate.rememberWalkStarter
import app.brokoli5191.umweg.feature.plan.PlanRoute
import app.brokoli5191.umweg.feature.plan.PlanViewModel
import app.brokoli5191.umweg.feature.settings.SettingsRoute
import app.brokoli5191.umweg.feature.settings.SettingsViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/**
 * The one screen of the app: planning with the settings behind it, or the walk while one is in
 * progress. Back during a walk leaves the app; the walk goes on in its notification. Light or
 * dark comes from AppCompat's night mode ([UmwegApplication]), which the theme follows.
 */
class MainActivity : AppCompatActivity() {
    /** The stop whose sheet a tapped notification opens. */
    private val openStop = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val app = application as UmwegApplication
        val container = app.container
        // Not in Application.onCreate: below Android 13 AppCompat applies the stored app language
        // when the first activity attaches, so only now do the channels get names in that language.
        app.createNotificationChannels(app)
        if (savedInstanceState == null) {
            takeStop(intent)
            // A new start, not a restore: the map's attribution text shows again, also in a
            // process that lived on (cached by the system, or kept by a walk's service).
            showMapAttributionAgain()
        }
        setContent {
            UmwegTheme {
                val plan = viewModel {
                    PlanViewModel(
                        geocoder = container.geocoder,
                        router = container.router,
                        locationSource = container.locationSource,
                        places = container.places,
                        visits = container.visits,
                        hiddenCategories = container.settings.settings.map { it.hiddenCategories },
                        language = container.appLanguage::current,
                        saved = createSavedStateHandle(),
                    )
                }
                val navigate = viewModel { NavigateViewModel(container.navigation, container.places) }
                val walk by container.navigation.state.collectAsStateWithLifecycle()
                WalkEnded(walk, plan::onWalkEnded)
                // Kept when a new language or appearance makes the screen again.
                var settingsShown by rememberSaveable { mutableStateOf(false) }
                // The plan screen's own state (the map's camera, the route drawn in) is kept while
                // the settings replace it, and dropped when a walk takes over.
                val saved = rememberSaveableStateHolder()
                if (walk is NavigationState.Idle) {
                    // A notification of a walk that has ended opens nothing.
                    LaunchedEffect(Unit) { openStop.value = null }
                    if (settingsShown) {
                        val settings = viewModel {
                            SettingsViewModel(
                                store = container.settings,
                                locales = container.appLocales,
                                icons = container.launcherIcons,
                                languages = BuildConfig.UI_LANGUAGES.toList(),
                                cities = container.places::packs,
                                licenses = container::openSourceNotices,
                                version = BuildConfig.VERSION_NAME,
                                repoUrl = BuildConfig.REPO_URL,
                            )
                        }
                        SettingsRoute(settings, onBack = { settingsShown = false })
                    } else {
                        saved.SaveableStateProvider(PLAN_STATE_KEY) {
                            PlanRoute(plan, onStart = rememberWalkStarter(container.navigation), onSettings = { settingsShown = true })
                        }
                    }
                } else {
                    LaunchedEffect(Unit) { saved.removeState(PLAN_STATE_KEY) }
                    val stop by openStop.collectAsStateWithLifecycle()
                    LaunchedEffect(stop) {
                        stop?.let {
                            navigate.onStopClick(it)
                            openStop.value = null
                        }
                    }
                    NavigateRoute(navigate)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        takeStop(intent)
    }

    /** Remembers the stop of a tapped notification while a walk is on or has just arrived; otherwise forgets one. */
    private fun takeStop(intent: Intent) {
        val active = (application as UmwegApplication).container.navigation.state.value !is NavigationState.Idle
        val stop = stopToOpen(intent, active)
        if (stop != null || !active) openStop.value = stop
    }
}

/** Where the plan screen's saved state is kept while the settings are shown. */
private const val PLAN_STATE_KEY = "plan"

/**
 * The stop a notification's [intent] asks to open; none when no walk is [active] (walking, or
 * on the arrival screen), whose stops it could be, or when Android redelivers the intent from
 * Recents, where it may be the one the task started with, long ago.
 */
internal fun stopToOpen(intent: Intent, active: Boolean): String? {
    val fromRecents = (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0
    return if (active && !fromRecents) intent.getStringExtra(NavigationHost.EXTRA_STOP) else null
}

/** Tells [onEnded] when a walk has ended, and whether it reached the destination. */
@Composable
private fun WalkEnded(state: NavigationState, onEnded: (arrived: Boolean) -> Unit) {
    var last by remember { mutableStateOf<NavigationState>(NavigationState.Idle) }
    LaunchedEffect(state) {
        if (state is NavigationState.Idle && last !is NavigationState.Idle) onEnded(last is NavigationState.Arrived)
        last = state
    }
}

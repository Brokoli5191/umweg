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
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import app.brokoli5191.umweg.feature.navigate.NavigateRoute
import app.brokoli5191.umweg.feature.navigate.NavigateViewModel
import app.brokoli5191.umweg.feature.navigate.NavigationHost
import app.brokoli5191.umweg.feature.navigate.NavigationState
import app.brokoli5191.umweg.feature.navigate.rememberWalkStarter
import app.brokoli5191.umweg.feature.plan.PlanRoute
import app.brokoli5191.umweg.feature.plan.PlanViewModel
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * The one screen of the app: planning, or the walk while one is in progress. Back during a
 * walk leaves the app; the walk goes on in its notification.
 */
class MainActivity : AppCompatActivity() {
    /** The stop whose sheet a tapped notification opens. */
    private val openStop = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val container = (application as UmwegApplication).container
        if (savedInstanceState == null) openStop.value = intent.getStringExtra(NavigationHost.EXTRA_STOP)
        setContent {
            UmwegTheme {
                val plan = viewModel {
                    PlanViewModel(
                        geocoder = container.geocoder,
                        router = container.router,
                        locationSource = container.locationSource,
                        places = container.places,
                        visits = container.visits,
                        language = container.appLanguage::current,
                    )
                }
                val navigate = viewModel { NavigateViewModel(container.navigation, container.places) }
                val walk by container.navigation.state.collectAsStateWithLifecycle()
                WalkEnded(walk, plan::onWalkEnded)
                if (walk is NavigationState.Idle) {
                    // A notification of a walk that has ended opens nothing.
                    LaunchedEffect(Unit) { openStop.value = null }
                    PlanRoute(plan, onStart = rememberWalkStarter(container.navigation))
                } else {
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
        intent.getStringExtra(NavigationHost.EXTRA_STOP)?.let { openStop.value = it }
    }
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

package app.brokoli5191.umweg.core.design.map

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import org.maplibre.android.maps.MapView

/**
 * Walks a [MapView] through its lifecycle callbacks one step at a time, so it never skips a
 * state, whether it follows the host lifecycle or leaves the composition early.
 * The view must already have received `onCreate`.
 */
internal class MapViewLifecycle(private val mapView: MapView) : LifecycleEventObserver {
    private var state = Lifecycle.State.CREATED

    override fun onStateChanged(source: LifecycleOwner, event: Lifecycle.Event) {
        if (event != Lifecycle.Event.ON_ANY) moveTo(event.targetState)
    }

    fun moveTo(target: Lifecycle.State) {
        while (state != target && state != Lifecycle.State.DESTROYED) {
            if (state < target) stepUp() else stepDown()
        }
    }

    private fun stepUp() {
        state = when (state) {
            Lifecycle.State.CREATED -> Lifecycle.State.STARTED.also { mapView.onStart() }
            Lifecycle.State.STARTED -> Lifecycle.State.RESUMED.also { mapView.onResume() }
            else -> error("Cannot move a MapView up from $state")
        }
    }

    private fun stepDown() {
        state = when (state) {
            Lifecycle.State.RESUMED -> Lifecycle.State.STARTED.also { mapView.onPause() }
            Lifecycle.State.STARTED -> Lifecycle.State.CREATED.also { mapView.onStop() }
            Lifecycle.State.CREATED -> Lifecycle.State.DESTROYED.also { mapView.onDestroy() }
            else -> error("Cannot move a MapView down from $state")
        }
    }
}

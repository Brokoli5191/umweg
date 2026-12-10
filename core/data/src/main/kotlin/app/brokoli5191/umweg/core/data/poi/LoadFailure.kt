package app.brokoli5191.umweg.core.data.poi

import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext

/**
 * Whether a request of one load has failed. The requests that stand or fall together, as the
 * blocks of one load of the cache (`PoiRepository`), carry the same one in their context, and
 * whoever sees a failure first sets [failed]. A request that waited for its turn at the
 * [WikimediaPacer] looks at it once the turn has come: the pacer sets it for a request that
 * failed before it gives the turn to the next, so no request of the load is sent after a failed
 * one, on whatever thread; the request whose turn it is is cancelled instead. The load still
 * fails with the failed request's own exception, not as cancelled, as long as that request
 * throws it without suspending after [failed] is set.
 */
internal class LoadFailure : AbstractCoroutineContextElement(Key) {
    companion object Key : CoroutineContext.Key<LoadFailure>

    @Volatile
    var failed = false
}

package app.brokoli5191.umweg.feature.navigate

import android.content.Context
import android.content.Intent

/** What the navigation needs from the app. The application class implements it. */
interface NavigationHost {
    val navigation: NavigationSession

    /** Brings the app to the front; with [stopId], that stop's sheet opens. */
    fun appIntent(context: Context, stopId: String? = null): Intent

    /**
     * [context] with the app's language (the per-app language, if one is set). Before Android 13
     * that applies to activities only, so a service's texts need this.
     */
    fun localized(context: Context): Context = context

    companion object {
        /** The extra of [appIntent] that names the stop whose sheet opens. */
        const val EXTRA_STOP = "app.brokoli5191.umweg.extra.STOP"
    }
}

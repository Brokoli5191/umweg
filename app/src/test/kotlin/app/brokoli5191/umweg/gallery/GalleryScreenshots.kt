package app.brokoli5191.umweg.gallery

import android.Manifest
import android.app.Application
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.core.app.ActivityOptionsCompat
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.umweg.core.data.location.LocationReadiness
import app.brokoli5191.umweg.feature.navigate.NavigateScreen
import app.brokoli5191.umweg.feature.navigate.NavigationSession
import app.brokoli5191.umweg.feature.navigate.rememberWalkStarter
import app.brokoli5191.umweg.feature.plan.PlanScreen
import app.brokoli5191.umweg.feature.settings.AttributionScreen
import app.brokoli5191.umweg.feature.settings.CitiesScreen
import app.brokoli5191.umweg.feature.settings.LicenseScreen
import app.brokoli5191.umweg.feature.settings.LicensesScreen
import app.brokoli5191.umweg.feature.settings.SettingsScreen
import app.brokoli5191.umweg.repoRoot
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Every screen and every state a user can meet, as pictures, for looking at before a release:
 * English and German, light and dark, font scale 1.0 and 2.0, a typical phone (411 x 891 dp)
 * and a small one (360 x 640 dp). Robolectric draws the real Compose screens; the map is a plain
 * stand-in. Runs only when asked for (tools/gallery/README.md):
 *
 *     ./gradlew :app:testDebugUnitTest --tests '*GalleryScreenshots*' -Pumweg.gallery=<directory>
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GalleryScreenshots {
    private val app: Application = ApplicationProvider.getApplicationContext()

    private fun renderer(): GalleryRenderer {
        val target = System.getProperty("umweg.gallery")
        assumeTrue("Runs with -Pumweg.gallery=<directory>", target != null)
        val dir = File(target!!).let { if (it.isAbsolute) it else repoRoot.resolve(it) }
        return GalleryRenderer(app, dir)
    }

    @Test
    fun planScreen() {
        val gallery = renderer()
        for ((name, state) in GalleryPlan.states) {
            gallery.render("plan", name) {
                PlanScreen(state, GalleryPlan.actions, onStart = {}, onSettings = {})
            }
        }
        println("gallery: ${gallery.written.size} plan pictures")
    }

    @Test
    fun walkScreen() {
        val gallery = renderer()
        for ((name, state) in GalleryWalk.states) {
            gallery.render("walk", name) { NavigateScreen(state, GalleryWalk.actions) }
        }
        println("gallery: ${gallery.written.size} walk pictures")
    }

    /** The dialogs of the walk starter: the real ones, reached the way a walker reaches them. */
    @Test
    fun walkStarterDialogs() {
        val gallery = renderer()
        val application = app
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val dialogs = listOf(
                Dialog("notifications", LocationReadiness.Ready, preciseLocation = true),
                Dialog("no-precise-location", LocationReadiness.Ready, preciseLocation = false),
                Dialog("location-off", LocationReadiness.LocationOff, preciseLocation = true, notificationsAsked = true),
                Dialog("no-play-services", LocationReadiness.NoPlayServices, preciseLocation = true, notificationsAsked = true),
            )
            for (dialog in dialogs) {
                gallery.render(
                    "starter",
                    dialog.name,
                    prepare = {
                        val shadow = shadowOf(application)
                        if (dialog.preciseLocation) shadow.grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION) else shadow.denyPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
                        application.getSharedPreferences("navigation", android.content.Context.MODE_PRIVATE).edit()
                            .putBoolean("notifications_asked", dialog.notificationsAsked).commit()
                    },
                ) {
                    val session = NavigationSession(GalleryStarter.location(dialog.readiness), GalleryStarter.router, GalleryStarter.visits, scope, elapsedMillis = { 0L })
                    CompositionLocalProvider(LocalActivityResultRegistryOwner provides DenyingRegistry) {
                        val start = rememberWalkStarter(session)
                        // The screen behind the dialog: the plan screen with a walk, as it is tapped there.
                        PlanScreen(GalleryPlan.states.first { it.first == "detour-2" }.second, GalleryPlan.actions, onStart = {}, onSettings = {})
                        LaunchedEffect(Unit) { start(GalleryStarter.walk) }
                    }
                }
            }
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun settingsScreens() {
        val gallery = renderer()
        for ((name, state) in GallerySettings.states) {
            gallery.render("settings", name, tall = true) {
                SettingsScreen(state, GallerySettings.actions, onOpen = {}, onBack = {})
            }
        }
        for ((name, state) in GallerySettings.cities) {
            gallery.render("cities", name, tall = true) { CitiesScreen(state, onBack = {}) }
        }
        for ((name, state) in GallerySettings.attribution) {
            gallery.render("attribution", name, tall = true) { AttributionScreen(state, onLicenses = {}, onBack = {}) }
        }
        gallery.render("licenses", "list", tall = true) { LicensesScreen(GallerySettings.licenses, onOpen = {}, onBack = {}) }
        gallery.render("licenses", "loading", tall = false) { LicensesScreen(null, onOpen = {}, onBack = {}) }
        val names = listOf("text", "link-only", "play-services-parts", "many-parts")
        for ((i, name) in names.withIndex()) {
            gallery.render("license", name, tall = true) { LicenseScreen(GallerySettings.licenses[i], onBack = {}) }
        }
        gallery.render("license", "not-found", tall = false) { LicenseScreen(null, onBack = {}) }
        println("gallery: ${gallery.written.size} settings pictures")
    }

    private data class Dialog(
        val name: String,
        val readiness: LocationReadiness,
        val preciseLocation: Boolean,
        val notificationsAsked: Boolean = false,
    )

    /** A phone that answers every permission question with no. */
    private object DenyingRegistry : ActivityResultRegistryOwner {
        override val activityResultRegistry = object : ActivityResultRegistry() {
            override fun <I : Any?, O : Any?> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
                val denied = mapOf(Manifest.permission.ACCESS_FINE_LOCATION to false, Manifest.permission.ACCESS_COARSE_LOCATION to false)
                @Suppress("UNCHECKED_CAST")
                dispatchResult(requestCode, denied as O)
            }
        }
    }
}

package app.brokoli5191.umweg.feature.navigate

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.LocaleList
import app.brokoli5191.umweg.core.wander.nav.RouteProgress
import app.brokoli5191.umweg.core.wander.nav.UpcomingManeuver
import app.brokoli5191.umweg.core.wander.poi.Member
import app.brokoli5191.umweg.core.wander.poi.Poi
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** The system speaks English; the app is set to German, which a service only gets from its host. */
@RunWith(RobolectricTestRunner::class)
class NavigationNotificationsTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()

    private class Host(private val language: String?) : NavigationHost {
        override val navigation: NavigationSession get() = error("not used")

        override fun appIntent(context: Context, stopId: String?) = Intent()

        override fun localized(context: Context): Context {
            if (language == null) return context
            val configuration = Configuration(context.resources.configuration).apply { setLocales(LocaleList(Locale.forLanguageTag(language))) }
            return context.createConfigurationContext(configuration)
        }
    }

    private fun title(host: NavigationHost): String? {
        val state = NavigationState.Walking(TestWalk.walk(), TestWalk.route, 800.0, emptyList(), 0.0, rerouting = true)
        val notification = NavigationNotifications(context, host).walk(state)
        return notification.extras.getString(Notification.EXTRA_TITLE)
    }

    @Test
    @Config(sdk = [28])
    fun onAndroid9TheTitleIsInTheAppLanguage() {
        assertEquals("Ich suche einen neuen Weg von hier...", title(Host("de")))
    }

    @Test
    @Config(sdk = [34])
    fun onAndroid14TheTitleIsInTheAppLanguage() {
        assertEquals("Ich suche einen neuen Weg von hier...", title(Host("de")))
    }

    @Test
    @Config(sdk = [28])
    fun withoutAnAppLanguageTheSystemOneIsUsed() {
        assertEquals("Finding a new way from here...", title(Host(null)))
    }

    // The system is set to Austria: the units are metric whatever the app's language; the words and the
    // decimal comma are the app language's.
    @Test
    @Config(sdk = [28], qualifiers = "de-rAT")
    fun theTimeLeftIsInTheAppLanguageToo() {
        val progress = app.brokoli5191.umweg.core.wander.nav.RouteProgress(0.0, 0.0, 1_800.0, 1_380.0, null, false)
        val state = NavigationState.Walking(TestWalk.walk(), TestWalk.route, 800.0, emptyList(), 0.0, progress = progress)
        val notification = NavigationNotifications(context, Host("de")).walk(state)
        val sub = notification.extras.getString(Notification.EXTRA_SUB_TEXT).orEmpty()
        assertTrue(sub, sub.startsWith("noch "))
        // 1800 m: the German decimal comma, which the English number format does not use.
        // The value is written with a no-break space.
        assertTrue(sub, sub.replace('\u00A0', ' ').contains("1,8 km"))
        val english = NavigationNotifications(context, Host("en")).walk(state).extras.getString(Notification.EXTRA_SUB_TEXT).orEmpty()
        assertFalse(english, english.contains("1,8"))
        // English in Austria: kilometers, not miles.
        assertTrue(english, english.replace('\u00A0', ' ').contains("1.8 km"))
    }

    private fun titleAt(along: Double, next: Int): String? {
        val route = TestWalk.route
        val maneuver = route.maneuvers[next]
        val ahead = (if (next == 1) 400.0 else 800.0) - along
        val progress = RouteProgress(along, 0.0, 800.0 - along, 640.0 - along, UpcomingManeuver(next, maneuver, ahead), arrived = false)
        val state = NavigationState.Walking(TestWalk.walk(), route, 800.0, emptyList(), 0.0, progress = progress)
        return NavigationNotifications(context, Host(null)).walk(state).extras.getString(Notification.EXTRA_TITLE)
    }

    @Test
    @Config(sdk = [28])
    fun theOngoingNotificationSaysWhichWayToStartUntilTheWalkerIs30MetersOn() {
        assertEquals("Walk east.", titleAt(5.0, next = 1))
        assertEquals("Turn left.", titleAt(40.0, next = 1))
    }

    @Test
    @Config(sdk = [28])
    fun atTheEndOfTheRouteTheNotificationDoesNotWaitForAPosition() {
        assertEquals("You have arrived.", titleAt(795.0, next = 2))
    }

    private val manager get() = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    private fun shownIds() = manager.activeNotifications.map { it.id }

    @Test
    @Config(sdk = [28])
    fun endingAWalkTakesTheArrivalAndAllPlacesPassedOutOfTheShade() {
        val notifications = NavigationNotifications(context, Host(null))
        val state = NavigationState.Walking(TestWalk.walk(), TestWalk.route, 800.0, emptyList(), 0.0)
        notifications.update(state)
        notifications.passing(TestWalk.fountain)
        notifications.passing(TestWalk.statue)
        notifications.passing(TestWalk.bench)
        notifications.arrived()
        assertEquals(5, shownIds().size)

        notifications.cancelAlong()
        // The ongoing notification belongs to the service; it goes with it.
        assertEquals(listOf(NavigationNotifications.WALK_ID), shownIds())
    }

    @Test
    @Config(sdk = [28])
    fun theScreenCanTakeThemOutAfterTheServiceIsGone() {
        NavigationNotifications(context, Host(null)).apply {
            passing(TestWalk.fountain)
            arrived()
        }
        assertEquals(2, shownIds().size)

        NavigationNotifications.cancelAlong(context)
        assertTrue(shownIds().isEmpty())
    }

    private fun passedTexts(host: Host, stop: Poi): Pair<String?, String?> {
        NavigationNotifications(context, host).passing(stop)
        val extras = manager.activeNotifications.single().notification.extras
        return extras.getString(Notification.EXTRA_TEXT) to extras.getString(Notification.EXTRA_SUB_TEXT)
    }

    private val stones = TestWalk.fountain.copy(
        id = "osm:node/9",
        name = null,
        members = listOf(Member("osm:node/9", "Anna Roth"), Member("osm:node/10", "Karl Roth")),
        group = "stolperstein|a|1",
    )

    @Test
    @Config(sdk = [28])
    fun aBundlePassedIsNamedByHowManyItHoldsWithItsCategoryUnderneath() {
        assertEquals("2 Stolpersteine" to "Brunnen", passedTexts(Host("de"), stones))
    }

    @Test
    @Config(sdk = [28])
    fun aBundlePassedInEnglish() {
        assertEquals("2 stumbling stones" to "fountain", passedTexts(Host(null), stones))
    }

    @Test
    @Config(sdk = [28])
    fun aNamedPlacePassedKeepsItsNameAndAnUnnamedOneIsNamedByItsCategory() {
        assertEquals("fountain", passedTexts(Host(null), TestWalk.fountain.copy(name = null)).first)
        assertEquals(null, passedTexts(Host(null), TestWalk.fountain.copy(name = null)).second)
        assertEquals("Marktbrunnen" to "fountain", passedTexts(Host(null), TestWalk.fountain.copy(name = "Marktbrunnen")))
    }

    private fun channelName(): CharSequence? =
        (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).getNotificationChannel("walk")?.name

    @Test
    @Config(sdk = [28])
    fun theChannelNamesFollowALanguageChangeWithoutAWalk() {
        val english = Host(null)
        english.createNotificationChannels(context)
        val before = channelName()

        Host("de").createNotificationChannels(context)
        assertEquals(context.getString(R.string.nav_channel_walk), before)
        assertEquals(localizedString(R.string.nav_channel_walk), channelName())
        assertNotEquals(before, channelName())
    }

    private fun localizedString(id: Int): String = Host("de").localized(context).getString(id)
}

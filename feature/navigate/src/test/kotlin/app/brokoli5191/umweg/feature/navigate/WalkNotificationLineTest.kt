package app.brokoli5191.umweg.feature.navigate

import android.app.Notification
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.LocaleList
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import app.brokoli5191.umweg.core.design.format.Formats
import app.brokoli5191.umweg.core.design.format.UnitSystem
import app.brokoli5191.umweg.core.design.format.systemLocale
import app.brokoli5191.umweg.core.wander.nav.RouteProgress
import app.brokoli5191.umweg.core.wander.nav.UpcomingManeuver
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The walk's notification on a phone set to a right-to-left language the app has no strings
 * for: the words fall back to English, while the times and distances are formatted in that
 * language, in its script. Laid out by the framework's notification template, whose texts take
 * a paragraph's direction from their first letter that has one, each value stands whole on its
 * line, its characters in the order they take on their own, and the line runs left to right
 * like its words. API 34 puts the runs of a line in order itself, API 37 through ICU ([isolated]).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34, 37])
class WalkNotificationLineTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()

    private class Host(private val language: String) : NavigationHost {
        override val navigation: NavigationSession get() = error("not used")

        override fun appIntent(context: Context, stopId: String?) = Intent()

        override fun localized(context: Context): Context {
            val configuration = Configuration(context.resources.configuration).apply { setLocales(LocaleList(Locale.forLanguageTag(language))) }
            return context.createConfigurationContext(configuration)
        }
    }

    /** 360 m before the first turn, 760 m and ten minutes from the end. */
    private val state: NavigationState.Walking get() {
        val route = TestWalk.route
        val progress = RouteProgress(40.0, 0.0, 760.0, 600.0, UpcomingManeuver(1, route.maneuvers[1], 360.0), arrived = false)
        return NavigationState.Walking(TestWalk.walk(), route, 800.0, emptyList(), 0.0, progress = progress)
    }

    /** The template's views, laid out in a window [rtl] or not, as wide as a phone's shade. */
    private fun shade(notification: Notification, rtl: Boolean): View {
        val root = FrameLayout(context)
        root.layoutDirection = if (rtl) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
        val views = Notification.Builder.recoverBuilder(context, notification).createContentView().apply(context, root)
        root.addView(views)
        root.measure(View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        root.layout(0, 0, root.measuredWidth, root.measuredHeight)
        return root
    }

    private fun View.textViews(): List<TextView> = when (this) {
        is TextView -> listOf(this)
        is ViewGroup -> (0 until childCount).flatMap { getChildAt(it).textViews() }
        else -> emptyList()
    }

    /** Where each character of [text] stands on its line, left and right edge in px; null for one that takes no room. */
    private fun Layout.places(text: CharSequence): List<ClosedFloatingPointRange<Float>?> {
        val bounds = FloatArray(4 * text.length)
        fillCharacterBounds(0, text.length, bounds, 0)
        return text.indices.map { i -> (bounds[4 * i]..bounds[4 * i + 2]).takeIf { it.endInclusive - it.start > 0.01f } }
    }

    /** [value]'s characters from the left, as the framework lays it out on its own. */
    private fun alone(value: String, line: TextView): String {
        val layout = StaticLayout.Builder.obtain(value, 0, value.length, line.paint, 10_000).setTextDirection(TextDirectionHeuristics.FIRSTSTRONG_LTR).build()
        val places = layout.places(value)
        return value.indices.filter { places[it] != null }.sortedBy { places[it]!!.start }.map { value[it] }.joinToString("")
    }

    /** What is wrong with [value] on the laid-out [line]: characters of the rest between its own, or its own in another order. */
    private fun problems(line: TextView, value: String, rtl: Boolean): List<String> {
        val text = line.text.toString()
        val start = text.indexOf(value)
        if (start < 0) return listOf("\"$value\" not in \"$text\"")
        val own = start until start + value.length
        val layout = line.layout
        val places = layout.places(text)
        val shown = own.filter { places[it] != null }
        val from = shown.minOf { places[it]!!.start }
        val to = shown.maxOf { places[it]!!.endInclusive }
        val between = text.indices.filter { it !in own && places[it] != null && (places[it]!!.start + places[it]!!.endInclusive) / 2 in from..to }
        val window = if (rtl) "right-to-left window" else "left-to-right window"
        val found = mutableListOf<String>()
        if (layout.getParagraphDirection(0) != Layout.DIR_LEFT_TO_RIGHT) found += "$window, \"$text\": the line runs right to left"
        if (between.isNotEmpty()) {
            found += "$window, \"$text\": \"${between.sortedBy { places[it]!!.start }.map { text[it] }.joinToString("")}\" stands between the parts of \"$value\""
        }
        val order = shown.sortedBy { places[it]!!.start }.map { text[it] }.joinToString("")
        val expected = alone(value, line)
        if (order != expected) found += "$window, \"$text\": \"$value\" reads \"$order\" from the left, on its own \"$expected\""
        return found
    }

    @Test
    fun hebrewTimesAndDistancesStayWholeInTheEnglishNotification() {
        val locale = Locale.forLanguageTag("he")
        val units = UnitSystem.forDevice(locale, systemLocale(context))
        val left = listOf(Formats.duration(600.0, locale), Formats.distance(760.0, locale, units))
        val ahead = Formats.distance(360.0, locale, units)
        val notification = NavigationNotifications(context, Host("he")).walk(state)
        val sub = notification.extras.getCharSequence(Notification.EXTRA_SUB_TEXT).toString()
        val text = notification.extras.getCharSequence(Notification.EXTRA_TEXT).toString()
        val found = mutableListOf<String>()
        for (rtl in listOf(false, true)) {
            val views = shade(notification, rtl).textViews()
            val subLine = views.single { it.text.toString() == sub }
            val textLine = views.single { it.text.toString() == text }
            for (value in left) found += problems(subLine, value, rtl)
            found += problems(textLine, ahead, rtl)
        }
        assertEquals("values of the walk's notification that do not stand whole on their line", emptyList<String>(), found)
    }

    /**
     * A value written right to left can start with a word as well as with a number (two hours and
     * some minutes start with the word for two hours), and a translation can put the distance
     * first: each value stays whole, first or second on its line.
     */
    @Test
    fun aRightToLeftValueStaysWholeFirstOrSecondOnItsLine() {
        val locale = Locale.forLanguageTag("he")
        val number = Formats.distance(760.0, locale, UnitSystem.forDevice(locale, systemLocale(context)))
        val word = Formats.duration(125 * 60.0, locale)
        assertTrue("\"$number\" starts with a number", number.first().isDigit())
        assertTrue("\"$word\" starts with a word", word.first().isLetter())
        val found = mutableListOf<String>()
        for ((first, second) in listOf(number to word, word to number)) {
            val line = TextView(context)
            line.text = context.getString(R.string.nav_notification_left, isolated(first), isolated(second))
            line.measure(View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
            line.layout(0, 0, line.measuredWidth, line.measuredHeight)
            for (value in listOf(first, second)) found += problems(line, value, rtl = false)
        }
        assertEquals("right-to-left values that do not stand whole on their line", emptyList<String>(), found)
    }
}

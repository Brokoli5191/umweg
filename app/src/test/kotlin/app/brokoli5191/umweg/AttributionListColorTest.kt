package app.brokoli5191.umweg

import android.app.Application
import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import android.widget.TextView
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.ContextCompat
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.umweg.core.data.settings.Appearance
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * MapLibre writes the entries of its attribution list (the map's "i") in `maplibre_blue`, from
 * the layout it inflates with the activity's context. Grey runs in night mode like dark, so the
 * color must come from the appearance's theme and not from the resource qualifiers: each look's
 * list is in its own pen.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class AttributionListColorTest {
    private val app: Application = ApplicationProvider.getApplicationContext()

    @Test
    fun everyLooksListIsInItsOwnPen() {
        for (appearance in Appearance.entries) {
            RuntimeEnvironment.setQualifiers(if (appearance.nightMode == AppCompatDelegate.MODE_NIGHT_YES) "+night" else "+notnight")
            val activity = ContextThemeWrapper(app, appearance.theme)
            val layout = app.resources.getIdentifier("maplibre_attribution_list_item", "layout", app.packageName)
            val entry = LayoutInflater.from(activity).inflate(layout, null) as TextView
            val pen = appearance.palette.colors.pen.toArgb()
            assertEquals("$appearance list entry", pen, entry.textColors.defaultColor)
            // The attribution icon's tint falls back to the same resource.
            val blue = app.resources.getIdentifier("maplibre_blue", "color", app.packageName)
            assertEquals("$appearance tint fallback", pen, ContextCompat.getColor(activity, blue))
        }
    }
}

package app.brokoli5191.umweg

import android.app.Application
import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import app.brokoli5191.umweg.core.design.R as DesignR
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** The plain Application: the real one starts MapLibre, which needs its native library.
 * The system is in English; per-app locales reach a service's context only through [inAppLocales]. */
@RunWith(RobolectricTestRunner::class)
class AppLocalesTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()

    @After
    fun reset() = AppCompatDelegate.setApplicationLocales(LocaleListCompat.getEmptyLocaleList())

    @Test
    @Config(sdk = [28], application = Application::class)
    fun onAndroid9TheAppLanguageIsApplied() {
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("de"))
        assertEquals("de", context.inAppLocales().getString(DesignR.string.ui_language))
    }

    // From Android 13 the system applies the app language to every context, and AppCompat
    // only reports it through an activity: with none, the context is left to the system.
    @Test
    @Config(sdk = [34], application = Application::class)
    fun onAndroid14WithoutAnActivityTheContextIsLeftToTheSystem() {
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("de"))
        assertSame(context, context.inAppLocales())
    }

    @Test
    @Config(sdk = [28], application = Application::class)
    fun withoutAnAppLanguageTheContextStaysAsItIs() {
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.getEmptyLocaleList())
        assertSame(context, context.inAppLocales())
    }
}

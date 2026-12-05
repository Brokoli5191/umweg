package app.brokoli5191.umweg.gallery

import android.app.Activity
import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.os.Looper
import android.view.View
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas as ComposeCanvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import app.brokoli5191.umweg.core.design.map.LocalMapStandIn
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import java.io.File
import java.time.Duration
import org.robolectric.Robolectric
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

/** The two languages the app ships. */
internal enum class GalleryLanguage(val tag: String) { English("en"), German("de") }

/** The two phones: a typical one and a small one, in dp. */
internal enum class GallerySize(val token: String, val widthDp: Int, val heightDp: Int) {
    Phone("phone", 411, 891),
    Small("small", 360, 640),
}

/** One cell of the matrix. */
internal data class Look(val language: GalleryLanguage, val dark: Boolean, val fontScale: Float, val size: GallerySize) {
    val theme: String get() = if (dark) "dark" else "light"
    val scale: String get() = "%.1f".format(java.util.Locale.ROOT, fontScale)
}

/**
 * Draws a composable the way the app would show it, in every [Look], and saves each as
 * `<screen>-<state>-<lang>-<theme>-<scale>-<size>.png` in [out]. Robolectric draws the real
 * Compose screens with native graphics; the map, which does not run on the JVM, is a plain
 * grid. Dialogs and sheets, which live in windows of their own, are drawn over the screen.
 */
internal class GalleryRenderer(private val app: Application, private val out: File) {
    /** The files written, by name. */
    val written = mutableListOf<String>()

    /**
     * @param tall also draw the page on a window as tall as [TALL_DP], so that a scrolling page
     *   shows whole (the files are named `<size>tall`).
     * @param inspection compose as in the IDE's preview: no network pictures, no live effects.
     * @param prepare runs before each draw, for what the screen reads from the phone.
     */
    fun render(
        screen: String,
        state: String,
        tall: Boolean = false,
        inspection: Boolean = true,
        prepare: () -> Unit = {},
        content: @Composable () -> Unit,
    ) {
        for (language in GalleryLanguage.entries) for (dark in listOf(false, true)) for (scale in listOf(1f, 2f)) for (size in GallerySize.entries) {
            val look = Look(language, dark, scale, size)
            draw(screen, state, look, size.token, size.heightDp, inspection, prepare, content)
            if (tall) draw(screen, state, look, size.token + "tall", TALL_DP, inspection, prepare, content)
        }
    }

    private fun draw(
        screen: String,
        state: String,
        look: Look,
        sizeToken: String,
        heightDp: Int,
        inspection: Boolean,
        prepare: () -> Unit,
        content: @Composable () -> Unit,
    ) {
        val night = if (look.dark) "night" else "notnight"
        RuntimeEnvironment.setQualifiers("${look.language.tag}-w${look.size.widthDp}dp-h${heightDp}dp-$night-xhdpi")
        RuntimeEnvironment.setFontScale(look.fontScale)
        prepare()
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val activity = controller.get()
        activity.enableEdgeToEdge()
        activity.setContent {
            val standIn: @Composable (PaddingValues) -> Unit = { MapStandIn(look.dark) }
            CompositionLocalProvider(LocalInspectionMode provides inspection, LocalMapStandIn provides standIn) {
                UmwegTheme(darkTheme = look.dark) { content() }
            }
        }
        shadowOf(Looper.getMainLooper()).idle()
        // A phone's status bar and gesture bar, empty: the screens keep clear of them.
        val density = app.resources.displayMetrics.density
        val bars = WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, (STATUS_BAR * density).toInt(), 0, 0))
            .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, (GESTURE_BAR * density).toInt()))
            .build()
        ViewCompat.dispatchApplyWindowInsets(activity.window.decorView, bars)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(SETTLE_SECONDS))
        val shot = capture(activity)
        controller.pause().stop().destroy()
        val name = "$screen-$state-${look.language.tag}-${look.theme}-${look.scale}-$sizeToken.png"
        out.mkdirs()
        out.resolve(name).outputStream().use { shot.compress(Bitmap.CompressFormat.PNG, 100, it) }
        shot.recycle()
        written += name
    }

    /** The activity's window with the windows opened over it (dialogs, sheets), in order. */
    private fun capture(activity: Activity): Bitmap {
        val decor = activity.window.decorView
        val bitmap = Bitmap.createBitmap(decor.width, decor.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val roots = windowRoots()
        val own = roots.indexOf(decor).coerceAtLeast(0)
        for (root in roots.drop(own)) {
            if (root.width == 0 || root.height == 0) continue
            val params = root.layoutParams as? WindowManager.LayoutParams
            if (root !== decor && params != null && params.flags and WindowManager.LayoutParams.FLAG_DIM_BEHIND != 0) {
                canvas.drawColor(AndroidColor.argb((params.dimAmount * 255).toInt(), 0, 0, 0))
            }
            // A dialog's window sits in the middle of the screen; a sheet's fills it.
            val x = if (root === decor) 0 else (decor.width - root.width) / 2
            val y = if (root === decor) 0 else (decor.height - root.height) / 2
            canvas.save()
            canvas.translate(x.toFloat(), y.toFloat())
            root.draw(canvas)
            canvas.restore()
        }
        return bitmap
    }

    /** The root views of every window of the process, the oldest first. */
    private fun windowRoots(): List<View> {
        val global = Class.forName("android.view.WindowManagerGlobal").getMethod("getInstance").invoke(null)
        val field = global.javaClass.getDeclaredField("mViews").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        return (field.get(global) as List<View>).toList()
    }

    private companion object {
        /** dp. */
        const val STATUS_BAR = 24f
        const val GESTURE_BAR = 16f

        /** dp; tall enough for the longest settings page at a font scale of 2. */
        const val TALL_DP = 4500
        const val SETTLE_SECONDS = 2L
    }
}

/** A plain stand-in for the map: paper-like ground with a faint street grid. */
@Composable
private fun MapStandIn(dark: Boolean) {
    val ground = if (dark) Color(0xFF1C1E21) else Color(0xFFE9E6DF)
    val line = if (dark) Color(0xFF2A2D31) else Color(0xFFD8D4CB)
    ComposeCanvas(Modifier.fillMaxSize().background(ground)) {
        val step = 48.dp.toPx()
        var x = 0f
        while (x < size.width) {
            drawLine(line, Offset(x, 0f), Offset(x, size.height), strokeWidth = 2.dp.toPx())
            x += step
        }
        var y = 0f
        while (y < size.height) {
            drawLine(line, Offset(0f, y), Offset(size.width, y), strokeWidth = 2.dp.toPx())
            y += step
        }
    }
}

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
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import app.brokoli5191.umweg.core.design.map.LocalMapStandIn
import app.brokoli5191.umweg.core.design.theme.Palette
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import java.io.File
import java.time.Duration
import org.robolectric.Robolectric
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

/**
 * The two languages the app ships, and English right to left (`rtl`): on a phone set to a
 * right-to-left language the app has no translation for, it shows English in a right-to-left
 * layout. Here its numbers and units are English too, as with Android's "Force RTL layout
 * direction"; a phone set to Arabic or Hebrew writes them in its own language. The direction is
 * given to Compose directly: Android takes a window's direction from its locale, and English
 * is left to right.
 */
internal enum class GalleryLanguage(val tag: String, val qualifiers: String, val direction: LayoutDirection = LayoutDirection.Ltr) {
    English("en", "en"),
    German("de", "de"),
    RightToLeft("rtl", "en", LayoutDirection.Rtl),
}

/** The phones: a typical one, a small one and the typical one on its side, in dp. */
internal enum class GallerySize(val token: String, val widthDp: Int, val heightDp: Int) {
    Phone("phone", 411, 891),
    Small("small", 360, 640),
    PhoneLand("phoneland", 891, 411),
}

/** One cell of the matrix. */
internal data class Look(val language: GalleryLanguage, val palette: Palette, val fontScale: Float, val size: GallerySize) {
    /** light, dark or grey. */
    val theme: String get() = palette.name.lowercase()
    val scale: String get() = "%.1f".format(java.util.Locale.ROOT, fontScale)
}

/**
 * Draws a composable the way the app would show it, in every [Look], and saves each as
 * `<screen>-<state>-<lang>-<theme>-<scale>-<size>.png` in [out]. Robolectric draws the real
 * Compose screens with native graphics; the map, which does not run on the JVM, is a plain
 * grid. Dialogs and sheets, which live in windows of their own, are drawn over the screen.
 */
internal class GalleryRenderer(private val app: Application, private val out: File) {
    /** UMWEG_GALLERY_ONLY, a regular expression for `<screen>-<state>`: draws only those, for trying a change. */
    private val only = System.getenv("UMWEG_GALLERY_ONLY")?.takeIf { it.isNotBlank() }?.toRegex()

    /** UMWEG_GALLERY_QUICK=1: only light, font 1.0, on the phone, and English unless [languages] says otherwise, for trying a change. */
    private val quick = System.getenv("UMWEG_GALLERY_QUICK") == "1"

    /** UMWEG_GALLERY_LANG, the [GalleryLanguage] tags to draw, separated by commas (`de,rtl`); all of them by default. */
    private val languages = System.getenv("UMWEG_GALLERY_LANG")?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }?.toSet()?.takeIf { it.isNotEmpty() }

    /** The files written, by name. */
    val written = mutableListOf<String>()

    /**
     * @param tall also draw the page on a window as tall as [TALL_DP], so that a scrolling page
     *   shows whole (the files are named `<size>tall`).
     * @param landscape also draw the page on the typical phone on its side (`phoneland`); for the
     *   screens that have a landscape layout worth looking at.
     * @param inspection compose as in the IDE's preview: no network pictures, no live effects.
     * @param prepare runs before each draw, for what the screen reads from the phone.
     */
    fun render(
        screen: String,
        state: String,
        tall: Boolean = false,
        landscape: Boolean = false,
        inspection: Boolean = true,
        prepare: () -> Unit = {},
        content: @Composable () -> Unit,
    ) {
        if (only != null && !only.matches("$screen-$state")) return
        for (language in GalleryLanguage.entries) for (palette in Palette.entries) for (scale in listOf(1f, 2f)) for (size in GallerySize.entries) {
            if (size == GallerySize.PhoneLand && !landscape) continue
            if (languages?.contains(language.tag) == false || (languages == null && quick && language != GalleryLanguage.English)) continue
            // Right to left moves things and turns text, it does not change a colour: the light look is enough.
            if (language == GalleryLanguage.RightToLeft && palette != Palette.Light) continue
            if (quick && (palette != Palette.Light || scale != 1f || size != GallerySize.Phone)) continue
            val look = Look(language, palette, scale, size)
            draw(screen, state, look, size.token, size.heightDp, inspection, prepare, content)
            if (tall && size != GallerySize.PhoneLand) draw(screen, state, look, size.token + "tall", TALL_DP, inspection, prepare, content)
        }
    }

    /** One picture of one [look]; [render] draws the matrix with it. */
    internal fun draw(
        screen: String,
        state: String,
        look: Look,
        sizeToken: String,
        heightDp: Int,
        inspection: Boolean,
        prepare: () -> Unit,
        content: @Composable () -> Unit,
    ) {
        // Dark and grey are both night mode, as in the app (UmwegActivity).
        val night = if (look.palette.colors.isDark) "night" else "notnight"
        val orientation = if (look.size.widthDp > heightDp) "land" else "port"
        RuntimeEnvironment.setQualifiers("${look.language.qualifiers}-w${look.size.widthDp}dp-h${heightDp}dp-$orientation-$night-xhdpi")
        RuntimeEnvironment.setFontScale(look.fontScale)
        prepare()
        // A phone's status bar and gesture bar, empty: the screens keep clear of them.
        giveWindowsTheBars()
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val activity = controller.get()
        activity.enableEdgeToEdge()
        activity.setContent {
            val standIn: @Composable (PaddingValues) -> Unit = { MapStandIn(look.palette) }
            CompositionLocalProvider(
                LocalInspectionMode provides inspection,
                LocalMapStandIn provides standIn,
                LocalLayoutDirection provides look.language.direction,
            ) {
                UmwegTheme(look.palette) { content() }
            }
        }
        // The activity's window has had its first traversal; the content, composed since, takes its
        // first insets from the window as it attaches. Nothing is measured without the bars.
        ViewCompat.dispatchApplyWindowInsets(activity.window.decorView, WindowInsetsCompat.Builder().build())
        settle(activity)
        val shot = capture(activity)
        controller.pause().stop().destroy()
        val name = "$screen-$state-${look.language.tag}-${look.theme}-${look.scale}-$sizeToken.png"
        out.mkdirs()
        out.resolve(name).outputStream().use { shot.compress(Bitmap.CompressFormat.PNG, 100, it) }
        shot.recycle()
        written += name
    }

    /**
     * Every window of the process, the activity's and those opened over it, answers each dispatch of
     * insets with what a phone gives it. Robolectric dispatches insets of its own on a window's first
     * traversal, none at all, after any dispatch made before it; a window is therefore not given the
     * bars once but asked for them whenever it is told its insets, so no frame timing is involved.
     *
     * What a phone gives, from the window's own parameters (read when the insets are dispatched):
     * a window that does not fit the system windows ([WindowManager.LayoutParams.getFitInsetsTypes]
     * has a bar) is laid out between the bars and sees none: Compose's `Dialog`, which also floats in
     * the middle of the screen. A window that does not fit and fills the screen, as the activity under
     * `enableEdgeToEdge` and material3's `ModalBottomSheet` (its own window, `decorFitsSystemWindows`
     * off) do, lies under both bars and sees both in full: 24 dp on top, 16 dp at the bottom. (Probed
     * with these libraries: the dialog's window has fit types 519, the sheet's and the activity's 0.)
     *
     * The windows are met as they are added: the list the window manager keeps of them is replaced
     * by one that lets the bars in before the first traversal.
     */
    private fun giveWindowsTheBars() {
        val global = Class.forName("android.view.WindowManagerGlobal").getMethod("getInstance").invoke(null)
        val field = global.javaClass.getDeclaredField("mViews").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        val views = field.get(global) as ArrayList<View>
        if (views is BarsGivingViews) return
        field.set(global, BarsGivingViews(views))
    }

    /** The window manager's list of window roots; it sees each one before the window is traversed. */
    private class BarsGivingViews(from: Collection<View>) : ArrayList<View>(from) {
        override fun add(element: View): Boolean {
            ViewCompat.setOnApplyWindowInsetsListener(element, ::barsFor)
            return super.add(element)
        }

        override fun add(index: Int, element: View) {
            ViewCompat.setOnApplyWindowInsetsListener(element, ::barsFor)
            super.add(index, element)
        }
    }

    /**
     * Runs frames until a picture of the screen, with its windows, stops changing: what is
     * measured in one frame and written down for the next (a panel's height, an effect that
     * opens a dialog, a sheet sliding in) has then arrived. The first [WARM_ROUNDS] rounds are not
     * looked at, as a sheet may show nothing new for a few frames before it starts to move; then
     * at most [MAX_ROUNDS] more, for screens that never rest.
     */
    private fun settle(activity: Activity) {
        val looper = shadowOf(Looper.getMainLooper())
        fun frames() {
            Snapshot.sendApplyNotifications()
            looper.idleFor(Duration.ofMillis(ROUND_MILLIS))
            Snapshot.sendApplyNotifications()
        }
        repeat(WARM_ROUNDS) { frames() }
        var last: Int? = null
        var steady = 0
        repeat(MAX_ROUNDS) {
            frames()
            val shot = capture(activity)
            val pixels = IntArray(shot.width * shot.height).also { shot.getPixels(it, 0, shot.width, 0, 0, shot.width, shot.height) }
            shot.recycle()
            val now = pixels.contentHashCode()
            steady = if (now == last) steady + 1 else 0
            last = now
            if (steady >= STEADY_ROUNDS) return
        }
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

    internal companion object {
        /** dp. */
        const val STATUS_BAR = 24f
        const val GESTURE_BAR = 16f

        /** dp; tall enough for the longest page (the license with 30 parts, GalleryStates) at a font scale of 2. */
        const val TALL_DP = 4500

        /** Rounds of [ROUND_MILLIS] of frames each: [WARM_ROUNDS] first, then until two rounds in a row draw the same. */
        const val ROUND_MILLIS = 150L
        const val WARM_ROUNDS = 8
        const val STEADY_ROUNDS = 2
        const val MAX_ROUNDS = 12
    }
}

/** A plain stand-in for the map: ground like its map style's, with a faint street grid. */
@Composable
private fun MapStandIn(palette: Palette) {
    val (ground, line) = when (palette) {
        Palette.Light -> Color(0xFFE9E6DF) to Color(0xFFD8D4CB)
        Palette.Dark -> Color(0xFF1C1E21) to Color(0xFF2A2D31)
        // The grey map's blocks and streets (styles/grey.json).
        Palette.Grey -> Color(0xFF131313) to Color(0xFF575757)
    }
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

/** What a phone's windows see of its bars; see [GalleryRenderer]. */
private fun barsFor(window: View, insets: WindowInsetsCompat): WindowInsetsCompat {
    val params = window.layoutParams as? WindowManager.LayoutParams ?: return insets
    val bars = WindowInsetsCompat.Type.statusBars() or WindowInsetsCompat.Type.navigationBars()
    val fits = params.fitInsetsTypes and bars != 0
    val fillsScreen = params.width == WindowManager.LayoutParams.MATCH_PARENT && params.height == WindowManager.LayoutParams.MATCH_PARENT
    if (fits || !fillsScreen) return ViewCompat.onApplyWindowInsets(window, insets)
    val density = window.resources.displayMetrics.density
    return WindowInsetsCompat.Builder()
        .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, (GalleryRenderer.STATUS_BAR * density).toInt(), 0, 0))
        .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, (GalleryRenderer.GESTURE_BAR * density).toInt()))
        .build()
}

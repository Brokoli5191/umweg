import com.android.build.api.variant.ApplicationAndroidComponentsExtension
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.kotlin.dsl.getByType
import org.gradle.kotlin.dsl.register
import umweg.design.SvgArtwork
import umweg.design.SvgArtworkException
import umweg.design.SvgArtworkReader
import umweg.design.VectorDrawableWriter

/**
 * Builds the hand-drawn adaptive launcher icon (`@mipmap/ic_launcher`) from the owner's
 * artwork in `design/app-icon/`: foreground, monochrome (themed icons) and background.
 */
class AppIconConventionPlugin : Plugin<Project> {
    override fun apply(target: Project): Unit = with(target) {
        val importAppIcon = tasks.register<ImportAppIconTask>("importAppIcon") {
            group = "umweg"
            description = "Converts design/app-icon/ into the adaptive launcher icon."
            iconDirectory.set(rootProject.layout.projectDirectory.dir("design/app-icon"))
            outputDirectory.set(layout.buildDirectory.dir("generated/umweg/res/appIcon"))
        }
        pluginManager.withPlugin("com.android.application") {
            extensions.getByType<ApplicationAndroidComponentsExtension>().onVariants { variant ->
                variant.sources.res?.addGeneratedSourceDirectory(importAppIcon, ImportAppIconTask::outputDirectory)
            }
        }
    }
}

@CacheableTask
abstract class ImportAppIconTask : DefaultTask() {
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val iconDirectory: DirectoryProperty

    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty

    @TaskAction
    fun import() {
        val dir = iconDirectory.get().asFile
        val out = outputDirectory.get().asFile.apply { deleteRecursively() }
        val drawables = out.resolve("drawable").apply { mkdirs() }

        val foreground = readLayer(dir.resolve("foreground.svg"))
        drawables.resolve("ic_launcher_foreground.xml").writeText(
            VectorDrawableWriter.write(foreground, "#FF" + foreground.color.drop(1), false, "design/app-icon/foreground.svg"),
        )
        val monochrome = readLayer(dir.resolve("monochrome.svg"))
        drawables.resolve("ic_launcher_monochrome.xml").writeText(
            VectorDrawableWriter.write(monochrome, "#FF000000", false, "design/app-icon/monochrome.svg"),
        )

        // The background is either a single color (background.txt) or artwork (background.svg).
        val backgroundSvg = dir.resolve("background.svg")
        val backgroundTxt = dir.resolve("background.txt")
        val background = when {
            backgroundSvg.isFile -> {
                val art = readLayer(backgroundSvg)
                drawables.resolve("ic_launcher_background.xml").writeText(
                    VectorDrawableWriter.write(art, "#FF" + art.color.drop(1), false, "design/app-icon/background.svg"),
                )
                "@drawable/ic_launcher_background"
            }
            backgroundTxt.isFile -> {
                val color = backgroundTxt.readText().trim().uppercase()
                if (!Regex("#[0-9A-F]{6}").matches(color)) {
                    throw GradleException("design/app-icon/background.txt: expected one color like #FBF8EC, got \"$color\"")
                }
                out.resolve("values").apply { mkdirs() }.resolve("ic_launcher_colors.xml").writeText(
                    """
                    |<?xml version="1.0" encoding="utf-8"?>
                    |<!-- Generated from design/app-icon/background.txt. Do not edit. -->
                    |<resources>
                    |    <color name="ic_launcher_background">$color</color>
                    |</resources>
                    |""".trimMargin(),
                )
                "@color/ic_launcher_background"
            }
            else -> throw GradleException("design/app-icon/ needs background.txt or background.svg")
        }

        val mipmaps = out.resolve("mipmap-anydpi").apply { mkdirs() }
        val adaptiveIcon = """
            |<?xml version="1.0" encoding="utf-8"?>
            |<!-- Generated from design/app-icon/. Do not edit. -->
            |<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
            |    <background android:drawable="$background" />
            |    <foreground android:drawable="@drawable/ic_launcher_foreground" />
            |    <monochrome android:drawable="@drawable/ic_launcher_monochrome" />
            |</adaptive-icon>
            |""".trimMargin()
        mipmaps.resolve("ic_launcher.xml").writeText(adaptiveIcon)
        mipmaps.resolve("ic_launcher_round.xml").writeText(adaptiveIcon)
    }

    /** An adaptive icon layer: 108 x 108 dp, one color, filled paths only. */
    private fun readLayer(file: java.io.File): SvgArtwork {
        if (!file.isFile) throw GradleException("design/app-icon/${file.name} is missing")
        val art = try {
            SvgArtworkReader.read(file.readText())
        } catch (e: SvgArtworkException) {
            throw GradleException("design/app-icon/${file.name}: ${e.message}")
        }
        if (art.width != 108f || art.height != 108f) {
            throw GradleException("design/app-icon/${file.name}: an adaptive icon layer is 108 x 108, not ${art.width} x ${art.height}")
        }
        return art
    }
}

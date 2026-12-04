import com.android.build.api.variant.LibraryAndroidComponentsExtension
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.SetProperty
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.kotlin.dsl.create
import org.gradle.kotlin.dsl.getByType
import org.gradle.kotlin.dsl.register
import umweg.design.SvgArtworkException
import umweg.design.SvgArtworkReader
import umweg.design.VectorDrawableWriter

/** Configures which delivered glyphs the build insists on. */
abstract class DesignAssetsExtension {
    /** Names (without `.svg`) that must exist in `design/glyphs/`; see docs/ASSETS.md. */
    abstract val requiredGlyphs: SetProperty<String>

    /** Glyphs that flip in right-to-left layouts (back/forward chevrons, never maneuver arrows). */
    abstract val autoMirroredGlyphs: SetProperty<String>
}

/**
 * Feeds the delivered artwork in `design/` into `:core:design` as generated Android
 * resources, so `design/` stays the single source (docs/SPEC.md, section 2). Changing an
 * asset is a file drop into `design/` plus a rebuild.
 */
class DesignAssetsConventionPlugin : Plugin<Project> {
    override fun apply(target: Project): Unit = with(target) {
        val designDir = rootProject.layout.projectDirectory.dir("design")
        val extension = extensions.create<DesignAssetsExtension>("designAssets")
        val copyHandFont = tasks.register<CopyHandFontTask>("copyHandFont") {
            group = "umweg"
            description = "Copies design/font/hand_regular.ttf into the generated res/font/."
            fontFile.set(designDir.file("font/hand_regular.ttf"))
            outputDirectory.set(layout.buildDirectory.dir("generated/umweg/res/handFont"))
        }
        val importGlyphs = tasks.register<ImportGlyphsTask>("importGlyphs") {
            group = "umweg"
            description = "Converts design/glyphs/*.svg into res/drawable/glyph_<name>.xml."
            glyphDirectory.set(designDir.dir("glyphs"))
            requiredGlyphs.set(extension.requiredGlyphs)
            autoMirroredGlyphs.set(extension.autoMirroredGlyphs)
            outputDirectory.set(layout.buildDirectory.dir("generated/umweg/res/glyphs"))
        }
        pluginManager.withPlugin("com.android.library") {
            extensions.getByType<LibraryAndroidComponentsExtension>().onVariants { variant ->
                variant.sources.res?.addGeneratedSourceDirectory(copyHandFont, CopyHandFontTask::outputDirectory)
                variant.sources.res?.addGeneratedSourceDirectory(importGlyphs, ImportGlyphsTask::outputDirectory)
            }
        }
    }
}

/** Copies the hand font to `<outputDirectory>/font/hand_regular.ttf`. */
@CacheableTask
abstract class CopyHandFontTask : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val fontFile: RegularFileProperty

    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty

    @TaskAction
    fun copy() {
        val out = outputDirectory.get().asFile
        out.deleteRecursively()
        val target = out.resolve("font/hand_regular.ttf")
        target.parentFile.mkdirs()
        fontFile.get().asFile.copyTo(target, overwrite = true)
    }
}

/**
 * Converts every SVG in `design/glyphs/` into `drawable/glyph_<name>.xml` (a name that
 * already starts with `glyph_` keeps it). Fails if a required glyph is missing or an SVG
 * breaks the asset rules: strokes, more than one color, anything but filled paths.
 */
@CacheableTask
abstract class ImportGlyphsTask : DefaultTask() {
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val glyphDirectory: DirectoryProperty

    @get:Input
    abstract val requiredGlyphs: SetProperty<String>

    @get:Input
    abstract val autoMirroredGlyphs: SetProperty<String>

    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty

    @TaskAction
    fun import() {
        val svgs = glyphDirectory.get().asFile.listFiles { file -> file.extension == "svg" }.orEmpty().sortedBy { it.name }
        val names = svgs.map { it.nameWithoutExtension }.toSet()
        val problems = mutableListOf<String>()
        (requiredGlyphs.get() - names).sorted().forEach { problems += "$it.svg: required, but missing" }
        (autoMirroredGlyphs.get() - names).sorted().forEach { problems += "$it.svg: marked auto-mirrored, but missing" }

        val drawables = outputDirectory.get().asFile.apply { deleteRecursively() }.resolve("drawable")
        drawables.mkdirs()
        for (svg in svgs) {
            val name = svg.nameWithoutExtension
            if (!RESOURCE_NAME.matches(name)) {
                problems += "${svg.name}: use lowercase letters, digits and underscores only"
                continue
            }
            try {
                val art = SvgArtworkReader.read(svg.readText())
                val drawable = if (name.startsWith("glyph_")) name else "glyph_$name"
                val xml = VectorDrawableWriter.write(
                    art,
                    fillColor = "#FF000000",
                    autoMirrored = name in autoMirroredGlyphs.get(),
                    source = "design/glyphs/${svg.name}",
                )
                drawables.resolve("$drawable.xml").writeText(xml)
            } catch (e: SvgArtworkException) {
                problems += "${svg.name}: ${e.message}"
            }
        }
        if (problems.isNotEmpty()) {
            throw GradleException(
                "design/glyphs/ does not meet docs/ASSETS.md:\n" + problems.joinToString("\n") { "  - $it" },
            )
        }
    }

    private companion object {
        val RESOURCE_NAME = Regex("[a-z][a-z0-9_]*")
    }
}

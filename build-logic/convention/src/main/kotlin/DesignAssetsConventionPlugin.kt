import com.android.build.api.variant.LibraryAndroidComponentsExtension
import org.gradle.api.DefaultTask
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.kotlin.dsl.getByType
import org.gradle.kotlin.dsl.register

/**
 * Feeds the delivered artwork in `design/` into `:core:design` as generated Android
 * resources, so `design/` stays the single source (docs/SPEC.md, section 2). Changing an
 * asset is a file drop into `design/` plus a rebuild.
 */
class DesignAssetsConventionPlugin : Plugin<Project> {
    override fun apply(target: Project): Unit = with(target) {
        val designDir = rootProject.layout.projectDirectory.dir("design")
        val copyHandFont = tasks.register<CopyHandFontTask>("copyHandFont") {
            group = "umweg"
            description = "Copies design/font/hand_regular.ttf into the generated res/font/."
            fontFile.set(designDir.file("font/hand_regular.ttf"))
            outputDirectory.set(layout.buildDirectory.dir("generated/umweg/res/handFont"))
        }
        pluginManager.withPlugin("com.android.library") {
            extensions.getByType<LibraryAndroidComponentsExtension>().onVariants { variant ->
                variant.sources.res?.addGeneratedSourceDirectory(copyHandFont, CopyHandFontTask::outputDirectory)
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

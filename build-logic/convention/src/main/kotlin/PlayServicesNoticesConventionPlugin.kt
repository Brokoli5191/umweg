import com.android.build.api.variant.ApplicationAndroidComponentsExtension
import groovy.json.JsonOutput
import groovy.json.JsonSlurper
import java.io.File
import java.util.zip.ZipFile
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.artifacts.component.ModuleComponentIdentifier
import org.gradle.api.artifacts.type.ArtifactTypeDefinition
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.kotlin.dsl.getByType
import org.gradle.kotlin.dsl.register

/**
 * The notices of the open-source code inside Google Play services, for the open-source licenses
 * page. AboutLibraries lists the Play services libraries themselves, under the Android SDK
 * License; the open-source parts they hold come with a list of their own in each AAR
 * (`third_party_licenses.json`, with the texts in `third_party_licenses.txt`). This writes them,
 * for each variant, to `@raw/play_services_notices`.
 */
class PlayServicesNoticesConventionPlugin : Plugin<Project> {
    override fun apply(target: Project): Unit = with(target) {
        pluginManager.withPlugin("com.android.application") {
            extensions.getByType<ApplicationAndroidComponentsExtension>().onVariants { variant ->
                val aars = variant.runtimeConfiguration.incoming.artifactView {
                    componentFilter { it is ModuleComponentIdentifier && it.group == PLAY_SERVICES_GROUP }
                    attributes { attribute(ArtifactTypeDefinition.ARTIFACT_TYPE_ATTRIBUTE, "aar") }
                }.files
                val collect = tasks.register<PlayServicesNoticesTask>(
                    "collect${variant.name.replaceFirstChar(Char::uppercaseChar)}PlayServicesNotices",
                ) {
                    group = "umweg"
                    description = "Collects the notices of the open-source code inside Google Play services."
                    libraries.from(aars)
                    outputDirectory.set(layout.buildDirectory.dir("generated/umweg/res/playServicesNotices/${variant.name}"))
                }
                variant.sources.res?.addGeneratedSourceDirectory(collect, PlayServicesNoticesTask::outputDirectory)
            }
        }
    }

    private companion object {
        const val PLAY_SERVICES_GROUP = "com.google.android.gms"
    }
}

/**
 * Writes `raw/play_services_notices.json`: `{"notices": [{"parts": [...], "text": "..."}]}`, one
 * entry for each license text, with every part that comes with it. The same part can come with
 * a different text in another AAR; then it is under both.
 */
@CacheableTask
abstract class PlayServicesNoticesTask : DefaultTask() {
    /** The Play services AARs in the variant's runtime classpath. */
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NAME_ONLY)
    abstract val libraries: ConfigurableFileCollection

    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty

    @TaskAction
    fun collect() {
        // "Kotlin" (the language) and "kotlin" (the protobuf runtime for it) are different parts.
        val texts = sortedMapOf<String, MutableSet<String>>(String.CASE_INSENSITIVE_ORDER.thenComparing(naturalOrder()))
        for (aar in libraries.files.sortedBy { it.name }) {
            for ((part, text) in read(aar)) texts.getOrPut(part) { linkedSetOf() } += text
        }

        // The same text, give or take white space, once, with every part under it.
        val notices = linkedMapOf<String, Pair<String, MutableList<String>>>()
        for ((part, partTexts) in texts) {
            for (text in partTexts) {
                notices.getOrPut(text.replace(WHITE_SPACE, " ")) { text to mutableListOf() }.second += part
            }
        }
        val json = JsonOutput.toJson(
            mapOf("notices" to notices.values.map { (text, parts) -> mapOf("parts" to parts, "text" to text) }),
        )
        val raw = outputDirectory.get().asFile.apply { deleteRecursively() }.resolve("raw").apply { mkdirs() }
        raw.resolve("play_services_notices.json").writeText(json)
    }

    /** The parts [aar] lists, each with its license text; none if it lists none. */
    private fun read(aar: File): List<Pair<String, String>> = ZipFile(aar).use { zip ->
        val index = zip.getEntry("third_party_licenses.json") ?: return emptyList()
        val all = zip.getEntry("third_party_licenses.txt")
            ?: throw GradleException("${aar.name}: third_party_licenses.json without third_party_licenses.txt")
        val bytes = zip.getInputStream(all).use { it.readBytes() }
        val entries = zip.getInputStream(index).use { JsonSlurper().parse(it) } as? Map<*, *>
            ?: throw GradleException("${aar.name}: third_party_licenses.json is not an object")
        entries.map { (part, range) ->
            // Offsets in bytes of the UTF-8 text.
            val start = ((range as? Map<*, *>)?.get("start") as? Number)?.toInt()
            val length = (range as? Map<*, *>)?.get("length") as? Number
            if (start == null || length == null || start < 0 || length.toInt() < 0 || start + length.toInt() > bytes.size) {
                throw GradleException("${aar.name}: third_party_licenses.json has no valid range for $part")
            }
            val text = String(bytes, start, length.toInt(), Charsets.UTF_8).replace("\r\n", "\n").trim()
            part.toString() to text
        }.filter { (_, text) -> text.isNotEmpty() }
    }

    private companion object {
        val WHITE_SPACE = Regex("\\s+")
    }
}

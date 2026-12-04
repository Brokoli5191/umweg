import org.gradle.api.JavaVersion
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.plugins.JavaPluginExtension
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinJvmProjectExtension

/**
 * Pure Kotlin/JVM module without Android dependencies.
 *
 * Registers `testDebugUnitTest` as an alias of `test`, so the standard check
 * `./gradlew assembleDebug testDebugUnitTest lintDebug` also runs these tests.
 */
class JvmLibraryConventionPlugin : Plugin<Project> {
    override fun apply(target: Project): Unit = with(target) {
        pluginManager.apply("org.jetbrains.kotlin.jvm")
        extensions.configure<JavaPluginExtension> {
            sourceCompatibility = JavaVersion.VERSION_17
            targetCompatibility = JavaVersion.VERSION_17
        }
        extensions.configure<KotlinJvmProjectExtension> {
            compilerOptions.jvmTarget.set(JvmTarget.JVM_17)
        }
        dependencies {
            "testImplementation"(libs.lib("junit"))
        }
        tasks.register("testDebugUnitTest") {
            group = "verification"
            description = "Alias of test, for parity with the Android modules."
            dependsOn("test")
        }
        configureTestRootDir()
    }
}

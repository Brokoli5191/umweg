import com.android.build.api.dsl.CommonExtension
import org.gradle.api.JavaVersion
import org.gradle.api.Project
import org.gradle.api.artifacts.MinimalExternalModuleDependency
import org.gradle.api.artifacts.VersionCatalog
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.api.provider.Provider
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.testing.Test
import org.gradle.kotlin.dsl.getByType
import org.gradle.kotlin.dsl.withType

internal val Project.libs: VersionCatalog
    get() = extensions.getByType<VersionCatalogsExtension>().named("libs")

internal fun VersionCatalog.versionInt(alias: String): Int =
    findVersion(alias).get().requiredVersion.toInt()

internal fun VersionCatalog.lib(alias: String): Provider<MinimalExternalModuleDependency> =
    findLibrary(alias).get()

/** Settings shared by the app and every Android library module. */
internal fun Project.configureAndroidCommon(android: CommonExtension) {
    android.compileSdk = libs.versionInt("compileSdk")
    android.compileSdkMinor = libs.versionInt("compileSdkMinor")
    android.defaultConfig.minSdk = libs.versionInt("minSdk")
    android.compileOptions.sourceCompatibility = JavaVersion.VERSION_17
    android.compileOptions.targetCompatibility = JavaVersion.VERSION_17
    android.testOptions.unitTests.isIncludeAndroidResources = true
    android.lint.apply {
        lintConfig = rootProject.file("lint.xml")
        abortOnError = true
        checkReleaseBuilds = false
    }
}

/**
 * Unit tests that check repository-wide inputs (strings, city packs, the hand font) find
 * the repository root through this system property. Those inputs are declared too: otherwise
 * a string changed in another module would leave the tests that read it up to date.
 */
internal fun Project.configureTestRootDir() {
    val root = rootProject.layout.projectDirectory
    val rootPath = root.asFile.absolutePath
    val repoFiles = rootProject.fileTree(root) {
        include("*/src/main/**", "*/*/src/main/**", "design/**", "docs/*.json", "licenses/**")
        exclude("**/build/**")
    }
    tasks.withType<Test>().configureEach {
        systemProperty("umweg.rootDir", rootPath)
        inputs.files(repoFiles).withPropertyName("repoFiles").withPathSensitivity(PathSensitivity.RELATIVE)
    }
}

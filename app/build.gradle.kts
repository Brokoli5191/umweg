import java.util.regex.Pattern

plugins {
    alias(libs.plugins.umweg.android.application)
    alias(libs.plugins.umweg.android.compose)
    // @mipmap/ic_launcher from design/app-icon/ (docs/ASSETS.md).
    alias(libs.plugins.umweg.app.icon)
    // The libraries' licenses, and the notices of the open-source code inside Play services, for
    // the open-source licenses page.
    alias(libs.plugins.aboutlibraries.android)
    alias(libs.plugins.umweg.play.services.notices)
}

/**
 * The languages the UI is translated into, for the language setting: the language of the
 * unqualified resources (res/resources.properties) and each `values-<qualifier>` folder of
 * :core:design that sets `ui_language` (docs/TRANSLATING.md). A translation needs no code.
 */
val uiLanguages: List<String> = run {
    val default = file("src/main/res/resources.properties").readLines()
        .first { it.startsWith("unqualifiedResLocale=") }
        .substringAfter('=').trim()
    val translated = rootProject.file("core/design/src/main/res").listFiles().orEmpty()
        .filter { it.name.startsWith("values-") }
        .filter { dir -> dir.resolve("strings.xml").let { it.isFile && it.readText().contains("name=\"ui_language\"") } }
        .map { dir ->
            // values-de, values-de-rAT, values-b+sr+Latn → de, de-AT, sr-Latn
            val qualifier = dir.name.removePrefix("values-")
            if (qualifier.startsWith("b+")) qualifier.removePrefix("b+").replace('+', '-') else qualifier.replace("-r", "-")
        }
    (listOf(default) + translated).distinct().sorted()
}

/**
 * Release signing from the environment: the release workflow decodes the keystore from the
 * repository's secrets and passes it here (.github/workflows/release.yml). Without
 * SIGNING_STORE_FILE, the release APK is built unsigned.
 */
val releaseKeystore: String? = providers.environmentVariable("SIGNING_STORE_FILE").orNull

fun signingSecret(name: String): String =
    providers.environmentVariable(name).orNull ?: error("SIGNING_STORE_FILE is set, $name is not")

android {
    namespace = "app.brokoli5191.umweg"

    defaultConfig {
        applicationId = "app.brokoli5191.umweg"
        versionCode = 3
        versionName = "1.2.0"

        // Endpoints live in gradle.properties, so a self-hosted instance needs no code change.
        for ((field, property) in listOf(
            "REPO_URL" to "umweg.repoUrl",
            "PHOTON_BASE_URL" to "umweg.photonBaseUrl",
            "VALHALLA_BASE_URL" to "umweg.valhallaBaseUrl",
            "OVERPASS_BASE_URL" to "umweg.overpassBaseUrl",
            "WIKIPEDIA_API_URL" to "umweg.wikipediaApiUrl",
            "WIKIDATA_API_URL" to "umweg.wikidataApiUrl",
            "COMMONS_API_URL" to "umweg.commonsApiUrl",
        )) {
            val value = providers.gradleProperty(property).get()
            buildConfigField("String", field, "\"$value\"")
        }
        buildConfigField("String[]", "UI_LANGUAGES", uiLanguages.joinToString(prefix = "{", postfix = "}") { "\"$it\"" })
    }

    buildFeatures {
        buildConfig = true
    }

    androidResources {
        // Per-app language on Android 13+: locales_config.xml from the shipped value folders.
        // The default folder is English, declared in res/resources.properties.
        generateLocaleConfig = true
    }

    bundle {
        // The in-app language switch needs every language in the base APK; without Play
        // Core there is no way to download one later.
        language {
            enableSplit = false
        }
    }

    signingConfigs {
        if (releaseKeystore != null) {
            create("release") {
                storeFile = file(releaseKeystore)
                storePassword = signingSecret("SIGNING_STORE_PASSWORD")
                keyAlias = signingSecret("SIGNING_KEY_ALIAS")
                keyPassword = signingSecret("SIGNING_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            // en-XA (accented, longer) and ar-XB (bidi) to catch truncation and RTL issues.
            isPseudoLocalesEnabled = true
        }
        release {
            signingConfig = signingConfigs.findByName("release")
            // MapLibre ships its native library for four ABIs; phones run the two ARM ones.
            // Debug keeps all four, for emulators.
            ndk {
                abiFilters += listOf("arm64-v8a", "armeabi-v7a")
            }
        }
    }
}

/**
 * The open-source licenses page lists every library in the APK, and the font, with its license.
 * AboutLibraries collects them while building, without the network: the license texts, with the
 * notices the BSD licenses ask to ship, are in aboutlibraries/licenses/. A library under any
 * other license stops the build until its notice is added. The Android SDK License is allowed
 * for Google Play services only, the one library the GPL permission in licenses/ names.
 */
aboutLibraries {
    offlineMode = true
    collect {
        configPath = file("aboutlibraries")
    }
    library {
        requireLicense = true
        // A BOM only lines up versions; there is nothing of it in the APK.
        exclusionPatterns.add(Pattern.compile(".*-bom"))
    }
    export {
        excludeFields.addAll("developers", "funding", "description", "organization", "scm", "website")
    }
    license {
        strictMode = com.mikepenz.aboutlibraries.plugin.StrictMode.FAIL
        allowedLicenses.addAll("Apache-2.0", "BSD-2-Clause", "BSD-3-Clause", "OFL-1.1")
        allowedLicensesMap = mapOf("ASDKL" to listOf("com.google.android.gms"))
    }
}

/**
 * The README's screenshot is made by a test that needs the network, Node and Playwright, so it
 * runs only when asked for: -Pumweg.hero=<png> (tools/hero/README.md).
 */
val heroScreenshot: String? = providers.gradleProperty("umweg.hero").orNull
tasks.withType<Test>().configureEach {
    if (heroScreenshot == null) exclude("app/brokoli5191/umweg/hero/**") else systemProperty("umweg.hero", heroScreenshot)
}

/**
 * The screenshot gallery (every screen and state, in both languages, themes, font scales and
 * two phone sizes) is rendered by a test that runs only when asked for:
 * -Pumweg.gallery=<output directory> (tools/gallery/README.md).
 */
val galleryOutput: String? = providers.gradleProperty("umweg.gallery").orNull
tasks.withType<Test>().configureEach {
    if (galleryOutput == null) {
        exclude("app/brokoli5191/umweg/gallery/**")
    } else {
        systemProperty("umweg.gallery", galleryOutput)
        // The pictures are the result: a run is never up to date.
        outputs.upToDateWhen { false }
        // Hundreds of pictures, some of them 9000 px tall, in one JVM.
        maxHeapSize = "3g"
    }
}

dependencies {
    implementation(project(":core:design"))
    implementation(project(":core:data"))
    implementation(project(":feature:plan"))
    implementation(project(":feature:navigate"))
    implementation(project(":feature:settings"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    // The image loader shares the app's HTTP client (User-Agent, Retry-After).
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    implementation(libs.aboutlibraries.core)

    testImplementation(libs.kotlinx.serialization.json)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.okhttp.mockwebserver)
}

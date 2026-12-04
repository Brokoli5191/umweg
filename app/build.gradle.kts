plugins {
    alias(libs.plugins.umweg.android.application)
    alias(libs.plugins.umweg.android.compose)
    // @mipmap/ic_launcher from design/app-icon/ (docs/ASSETS.md).
    alias(libs.plugins.umweg.app.icon)
}

android {
    namespace = "app.brokoli5191.umweg"

    defaultConfig {
        applicationId = "app.brokoli5191.umweg"
        versionCode = 1
        versionName = "0.1.0"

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

    buildTypes {
        debug {
            // en-XA (accented, longer) and ar-XB (bidi) to catch truncation and RTL issues.
            isPseudoLocalesEnabled = true
        }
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

    testImplementation(libs.kotlinx.serialization.json)
}

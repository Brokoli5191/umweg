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

        val repoUrl = providers.gradleProperty("umweg.repoUrl").get()
        buildConfigField("String", "REPO_URL", "\"$repoUrl\"")
    }

    buildFeatures {
        buildConfig = true
    }

    androidResources {
        // Per-app language on Android 13+: locales_config.xml from the shipped value folders.
        // The default folder is English, declared in res/resources.properties.
        generateLocaleConfig = true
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

    testImplementation(libs.kotlinx.serialization.json)
}

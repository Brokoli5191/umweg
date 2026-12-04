plugins {
    alias(libs.plugins.umweg.android.library)
    alias(libs.plugins.umweg.android.compose)
    alias(libs.plugins.umweg.design.assets)
}

android {
    namespace = "app.brokoli5191.umweg.core.design"

    buildFeatures {
        buildConfig = true
    }

    defaultConfig {
        val tilesBaseUrl = providers.gradleProperty("umweg.tilesBaseUrl").get()
        buildConfigField("String", "TILES_BASE_URL", "\"$tilesBaseUrl\"")
    }
}

dependencies {
    // Features build on the theme and Material 3 types exposed here.
    api(platform(libs.androidx.compose.bom))
    api(libs.androidx.compose.material3)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.maplibre.android)
    // MapLibre declares OkHttp only at runtime scope; MapSetup hands it our client.
    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)
}

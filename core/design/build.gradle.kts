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
        // For the instrumented tests: a real map's camera, on a device or an emulator.
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
}

designAssets {
    // The delivered glyph set (docs/ASSETS.md). The build fails if one is missing.
    requiredGlyphs.addAll(
        "cat_art", "cat_tree", "cat_historic", "cat_curiosity", "cat_fountain", "cat_park", "cat_notable",
        "marker_start", "marker_destination", "marker_position", "marker_rail_stop",
        "turn_straight", "turn_slight_left", "turn_left", "turn_sharp_left", "turn_slight_right",
        "turn_right", "turn_sharp_right", "turn_uturn", "turn_arrive", "turn_stairs", "turn_generic",
        "ui_plus", "ui_close", "ui_search", "ui_recenter", "ui_eye", "ui_eye_off", "ui_settings",
        "ui_back", "ui_external_link", "ui_info", "ui_end",
        "glyph_notification",
    )
    // Back/forward chevrons flip in right-to-left layouts; maneuver arrows never do.
    autoMirroredGlyphs.add("ui_back")
}

dependencies {
    // Features build on the theme and Material 3 types exposed here.
    api(platform(libs.androidx.compose.bom))
    api(libs.androidx.compose.material3)
    // Map overlays take positions in the shared geometry type.
    api(project(":core:wander"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.maplibre.android)
    // MapLibre declares OkHttp only at runtime scope; MapSetup hands it our client.
    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)
    // Pictures in the stop sheet; the app configures the loader (UmwegApplication).
    implementation(libs.coil.compose)

    // android.icu formatting runs on Robolectric's Android.
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.compose.ui.test.junit4)
    // The empty activity the Compose rule starts, merged into the debug variant's manifest.
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    // MapLibre's native map does not run on the JVM: the camera on a real map is an instrumented
    // test. The Compose rule brings the JUnit runner and AndroidJUnitRunner with it.
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
}

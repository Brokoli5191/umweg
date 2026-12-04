plugins {
    alias(libs.plugins.umweg.android.library)
    alias(libs.plugins.umweg.android.compose)
    alias(libs.plugins.umweg.design.assets)
}

android {
    namespace = "app.brokoli5191.umweg.core.design"
}

dependencies {
    // Features build on the theme and Material 3 types exposed here.
    api(platform(libs.androidx.compose.bom))
    api(libs.androidx.compose.material3)
}

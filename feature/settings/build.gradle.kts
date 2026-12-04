plugins {
    alias(libs.plugins.umweg.android.library)
    alias(libs.plugins.umweg.android.compose)
}

android {
    namespace = "app.brokoli5191.umweg.feature.settings"
}

dependencies {
    implementation(project(":core:design"))
}

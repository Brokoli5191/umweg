plugins {
    alias(libs.plugins.umweg.android.library)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "app.brokoli5191.umweg.core.data"
}

dependencies {
    api(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)
}

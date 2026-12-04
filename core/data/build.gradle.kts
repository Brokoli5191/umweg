plugins {
    alias(libs.plugins.umweg.android.library)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "app.brokoli5191.umweg.core.data"
}

dependencies {
    api(project(":core:wander"))
    api(libs.okhttp)
    api(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.coroutines.play.services)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.play.services.location)
    implementation(libs.androidx.core.ktx)

    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.kotlinx.coroutines.test)
}

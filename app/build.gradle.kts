plugins {
    alias(libs.plugins.umweg.android.application)
    alias(libs.plugins.umweg.android.compose)
}

android {
    namespace = "app.brokoli5191.umweg"

    defaultConfig {
        applicationId = "app.brokoli5191.umweg"
        versionCode = 1
        versionName = "0.1.0"
    }
}

dependencies {
    implementation(project(":core:design"))
    implementation(project(":feature:plan"))
    implementation(project(":feature:navigate"))
    implementation(project(":feature:settings"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.activity.compose)
}

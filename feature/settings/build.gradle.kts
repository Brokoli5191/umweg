plugins {
    alias(libs.plugins.umweg.android.library)
    alias(libs.plugins.umweg.android.compose)
}

android {
    namespace = "app.brokoli5191.umweg.feature.settings"
}

dependencies {
    implementation(project(":core:design"))
    implementation(project(":core:data"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)

    testImplementation(libs.kotlinx.coroutines.test)
}

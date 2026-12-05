plugins {
    alias(libs.plugins.umweg.android.library)
    alias(libs.plugins.umweg.android.compose)
}

android {
    namespace = "app.brokoli5191.umweg.feature.navigate"
}

dependencies {
    implementation(project(":core:design"))
    implementation(project(":core:data"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.service)
    implementation(libs.coil.compose)

    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.compose.ui.test.junit4)
    // The empty activity the Compose rule starts, merged into the debug variant's manifest.
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}

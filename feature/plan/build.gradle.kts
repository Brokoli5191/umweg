plugins {
    alias(libs.plugins.umweg.android.library)
    alias(libs.plugins.umweg.android.compose)
}

android {
    namespace = "app.brokoli5191.umweg.feature.plan"
}

dependencies {
    implementation(project(":core:design"))
    implementation(project(":core:data"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)

    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.kotlinx.serialization.json)
    // The timing harness opens the place cache, a Room database.
    testImplementation(libs.androidx.room.runtime)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.compose.ui.test.junit4)
    // The empty activity the Compose rule starts, merged into the debug variant's manifest.
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}

// The timing harness (src/test/.../timing) runs only when asked for: -Pumweg.timing=<report file>,
// optionally -Pumweg.timing.walks=walk1,walk4, -Pumweg.timing.city=sparse and
// -Pumweg.timing.parks=false (parks as points, without their ground). It takes minutes, in real
// time.
val timingReport: String? = providers.gradleProperty("umweg.timing").orNull
val timingWalks: String? = providers.gradleProperty("umweg.timing.walks").orNull
val timingCity: String? = providers.gradleProperty("umweg.timing.city").orNull
val timingParks: String? = providers.gradleProperty("umweg.timing.parks").orNull
val repositoryRoot: String = rootDir.absolutePath
tasks.withType<Test>().configureEach {
    if (timingReport == null) {
        exclude("**/timing/PlanTimingHarness*")
    } else {
        systemProperty("umweg.timing", timingReport)
        systemProperty("umweg.rootDir", repositoryRoot)
        timingWalks?.let { systemProperty("umweg.timing.walks", it) }
        timingCity?.let { systemProperty("umweg.timing.city", it) }
        timingParks?.let { systemProperty("umweg.timing.parks", it) }
        outputs.upToDateWhen { false }
        maxHeapSize = "2g"
    }
}

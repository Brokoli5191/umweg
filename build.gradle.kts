// Declaring the Kotlin plugins here (apply false) aligns the Kotlin Gradle plugin that
// AGP's built-in Kotlin uses to the catalog version.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.aboutlibraries.android) apply false
}

// The rules of the design asset import (build-logic) run with the standard unit-test task.
tasks.register("testDebugUnitTest") {
    group = "verification"
    description = "Runs the build-logic tests."
    dependsOn(gradle.includedBuild("build-logic").task(":convention:test"))
}

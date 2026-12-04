// Wander routing: pure Kotlin, no Android dependencies (docs/SPEC.md, section 5).
plugins {
    alias(libs.plugins.umweg.jvm.library)
    // Places are cached as JSON (core:data); the model carries the annotations.
    alias(libs.plugins.kotlin.serialization)
}

dependencies {
    implementation(libs.kotlinx.serialization.json)

    // The planner asks a suspending Router.
    testImplementation(libs.kotlinx.coroutines.test)
}

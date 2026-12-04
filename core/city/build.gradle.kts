// City pack model, loading and area matching: pure Kotlin (docs/SPEC.md, section 4).
plugins {
    alias(libs.plugins.umweg.jvm.library)
    alias(libs.plugins.kotlin.serialization)
}

dependencies {
    implementation(libs.kotlinx.serialization.json)
}

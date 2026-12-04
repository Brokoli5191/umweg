// City pack model, loading and area matching: pure Kotlin (docs/SPEC.md, section 4).
plugins {
    alias(libs.plugins.umweg.jvm.library)
    alias(libs.plugins.kotlin.serialization)
}

dependencies {
    api(project(":core:wander"))
    implementation(libs.kotlinx.serialization.json)

    testImplementation(libs.json.schema.validator)
}

// CitySchemaTest reads the packs from app/ and the schemas from docs/.
tasks.withType<Test>().configureEach {
    inputs.dir(rootProject.file("app/src/main/assets/cities"))
        .withPropertyName("cityPacks").withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.dir(rootProject.file("app/src/main/assets/curated"))
        .withPropertyName("curated").withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.files(rootProject.file("docs/city.schema.json"), rootProject.file("docs/curated.schema.json"))
        .withPropertyName("schemas").withPathSensitivity(PathSensitivity.RELATIVE)
}

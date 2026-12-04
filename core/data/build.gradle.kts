plugins {
    alias(libs.plugins.umweg.android.library)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

android {
    namespace = "app.brokoli5191.umweg.core.data"
}

dependencies {
    api(project(":core:wander"))
    api(project(":core:city"))
    api(libs.okhttp)
    api(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.coroutines.play.services)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.play.services.location)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.sqlite.framework)
    ksp(libs.androidx.room.compiler)

    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
}

// CitySourcesTest maps recorded answers with the shipped wien pack.
tasks.withType<Test>().configureEach {
    inputs.dir(rootProject.file("app/src/main/assets/cities"))
        .withPropertyName("cityPacks").withPathSensitivity(PathSensitivity.RELATIVE)
}

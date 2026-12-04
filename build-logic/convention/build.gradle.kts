import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    `kotlin-dsl`
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_17
    }
}

dependencies {
    compileOnly(libs.android.gradlePlugin)
    compileOnly(libs.kotlin.gradlePlugin)
    compileOnly(libs.compose.gradlePlugin)
    testImplementation(libs.junit)
}

gradlePlugin {
    plugins {
        register("androidApplication") {
            id = "umweg.android.application"
            implementationClass = "AndroidApplicationConventionPlugin"
        }
        register("androidLibrary") {
            id = "umweg.android.library"
            implementationClass = "AndroidLibraryConventionPlugin"
        }
        register("androidCompose") {
            id = "umweg.android.compose"
            implementationClass = "AndroidComposeConventionPlugin"
        }
        register("designAssets") {
            id = "umweg.design.assets"
            implementationClass = "DesignAssetsConventionPlugin"
        }
        register("appIcon") {
            id = "umweg.app.icon"
            implementationClass = "AppIconConventionPlugin"
        }
        register("playServicesNotices") {
            id = "umweg.play.services.notices"
            implementationClass = "PlayServicesNoticesConventionPlugin"
        }
        register("jvmLibrary") {
            id = "umweg.jvm.library"
            implementationClass = "JvmLibraryConventionPlugin"
        }
    }
}

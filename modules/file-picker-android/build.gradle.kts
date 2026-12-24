import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
}

// Answers the file picker API on a phone, with the system's own picker. Android only, since the picker exists nowhere else.
kotlin {
    jvmToolchain(25)

    android {
        namespace = "dev.hivens.filepicker.android"
        compileSdk { launcherApi(providers) }
        minSdk = 31
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_25)
        }
    }

    sourceSets {
        getByName("androidMain") {
            dependencies {
                api(project(":modules:file-picker-api"))
                api(project(":kernel:module-api"))
                implementation(libs.filekit.core)
                implementation(libs.filekit.dialogs.compose)
                implementation(libs.slf4j.api)
            }
        }
    }
}

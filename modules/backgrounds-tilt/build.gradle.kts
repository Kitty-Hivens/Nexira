import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.compose)
    alias(libs.plugins.kotlin.compose.compiler)
    alias(libs.plugins.android.kmp.library)
}

// The tilt of a phone as what moves the wallpaper. Android only, since the sensor is its.
kotlin {
    jvmToolchain(25)

    android {
        namespace = "dev.hivens.backgrounds.tilt"
        compileSdk { launcherApi(providers) }
        minSdk = 31
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_25)
        }
    }

    sourceSets {
        getByName("androidMain") {
            dependencies {
                api(project(":modules:background-api"))
                api(project(":kernel:module-api"))
                implementation(libs.compose.runtime)
                implementation(libs.compose.ui)
            }
        }
    }
}

import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
}

// Answers the clipboard contract on a phone.
kotlin {
    jvmToolchain(25)

    android {
        namespace = "dev.hivens.clipboard.android"
        compileSdk { launcherApi(providers) }
        minSdk = 31
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_25)
        }
    }

    sourceSets {
        getByName("androidMain") {
            dependencies {
                api(project(":host:clipboard-api"))
                implementation(project(":host:android-context"))
            }
        }
    }
}

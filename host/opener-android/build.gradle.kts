import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
}

// Answers the opener contract on a phone, with an intent the system finds an application for.
kotlin {
    jvmToolchain(25)

    android {
        namespace = "dev.hivens.opener.android"
        compileSdk { launcherApi(providers) }
        minSdk = 31
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_25)
        }
    }

    sourceSets {
        getByName("androidMain") {
            dependencies {
                api(project(":host:opener-api"))
                implementation(project(":host:android-context"))
                implementation(libs.slf4j.api)
            }
        }
    }
}

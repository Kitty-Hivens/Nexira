import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
}

// Answers the playback API on a phone, with Media3 over the system's decoders and its audio focus.
kotlin {
    jvmToolchain(25)

    android {
        namespace = "dev.hivens.playback.media3"
        compileSdk { launcherApi(providers) }
        minSdk = 31
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_25)
        }
    }

    sourceSets {
        getByName("androidMain") {
            dependencies {
                api(project(":modules:playback-api"))
                api(project(":kernel:module-api"))
                implementation(project(":host:android-context"))
                implementation(libs.media3.exoplayer)
                implementation(libs.slf4j.api)
            }
        }
    }
}

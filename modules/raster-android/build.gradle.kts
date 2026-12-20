import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
}

// The Android graphics library answering the raster codec contract on a phone: encoded bytes in, straight RGBA or
// PNG out. Android only, since BitmapFactory exists nowhere else. It finds its way to callers the same way as the
// desktop codec, as a service of the contract in META-INF/services.
kotlin {
    jvmToolchain(25)

    android {
        namespace = "dev.hivens.raster.android"
        compileSdk { launcherApi(providers) }
        minSdk = 31
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_25)
        }
    }

    sourceSets {
        getByName("androidMain") {
            dependencies {
                api(project(":modules:raster-api"))
            }
        }
    }
}

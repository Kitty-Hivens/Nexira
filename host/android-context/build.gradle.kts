import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
}

// The application's context on a phone, for a provider found on the class path, which is handed nothing as it is made.
// No provider itself: the phone's providers each depend on it, and it knows none of them.
kotlin {
    jvmToolchain(25)

    android {
        namespace = "dev.hivens.android.context"
        compileSdk { launcherApi(providers) }
        minSdk = 31
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_25)
        }
    }
}

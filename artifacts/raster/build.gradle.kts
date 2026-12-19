import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
}

// A picture as its pixels, for a part that reads them and draws nothing: what a skin is told apart by, whether a file a
// person picked is a picture at all. It names no toolkit, so whoever reads pixels does not bring one in with them.
kotlin {
    jvmToolchain(25)
    jvm()
    android {
        namespace = "dev.hivens.raster"
        compileSdk { launcherApi(providers) }
        minSdk = 31
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_25)
        }
    }

    sourceSets {
        getByName("jvmMain") {
            dependencies {
                implementation(libs.skiko.awt)
            }
        }
        getByName("jvmTest") {
            dependencies {
                implementation(kotlin("test"))
                implementation(libs.skiko.awt.runtime)
            }
        }
    }
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

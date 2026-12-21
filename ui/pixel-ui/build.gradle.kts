import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.compose)
    alias(libs.plugins.kotlin.compose.compiler)
    alias(libs.plugins.android.kmp.library)
}

// The pixel interface's components, for the sky and for every section that opens over the scene: the book with its
// pages and tabs, a pack's entry in it, the dialogue box, the pack plate with its Play button, the wordmark, the pixel
// faces and the text helpers, and the hover and press sounds asked of the look. What stands on them marks its top as a
// ledge for the background's snow. Pixel faces bundled: Press Start 2P and Monocraft, both SIL OFL.
kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin skips
    // them. Set here, org.gradle.jvm.version matches the JDK 25 modules.
    jvmToolchain(25)

    jvm()
    android {
        namespace = "dev.hivens.pixel.ui"
        compileSdk { launcherApi(providers) }
        minSdk = 31
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_25)
        }
        // Compose resources travel as assets of the Android library, which are only packaged when the
        // library takes part in resource processing.
        androidResources {
            enable = true
        }
    }

    sourceSets {
        val jvmSharedMain = create("jvmSharedMain") {
            dependsOn(getByName("commonMain"))
        }
        getByName("jvmMain").dependsOn(jvmSharedMain)
        getByName("androidMain").dependsOn(jvmSharedMain)

        getByName("commonMain") {
            dependencies {
                implementation(libs.compose.runtime)
                implementation(libs.compose.components.resources)
            }
        }

        getByName("jvmSharedMain") {
            dependencies {
                api(project(":modules:background-api"))
                api(project(":ui:pixel-art"))
                // Movements are roles of the motion axis, so the person's look and reduced motion reach them.
                api(project(":look:motion-api"))
                // Presses ask the cursor axis for their pointer, so the person's look decides it.
                api(project(":look:cursor-api"))
                // Presses, pages and letters ask the sound axis for their sound, so the person's look decides it.
                api(project(":look:sound-api"))
                implementation(libs.compose.foundation)
            }
        }

        getByName("jvmTest") {
            dependencies {
                implementation(project.dependencies.testFixtures(project(":host:toolkit-compose")))
                implementation(kotlin("test"))
                // The faces drawn off screen, which needs Skia for this machine.
                implementation(compose.desktop.currentOs)
            }
        }
    }
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

compose.resources {
    packageOfResClass = "dev.hivens.pixel.ui.generated.resources"
    generateResClass = always
}

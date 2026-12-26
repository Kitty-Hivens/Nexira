import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.compose)
    alias(libs.plugins.kotlin.compose.compiler)
    alias(libs.plugins.android.kmp.library)
}

// The parts the pages of content share, drawn with the kit: a loader's own mark, how long ago something happened, a
// gallery of shots with its lightbox, and a picture loaded ahead of being drawn. No screen, no widget and no key of
// its own. A video the gallery opens plays in the window's own player, which whoever draws the gallery hands it.
kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin skips
    // them. Set here, org.gradle.jvm.version matches the JDK 25 modules.
    jvmToolchain(25)

    jvm()
    android {
        namespace = "dev.hivens.content.kit"
        compileSdk { launcherApi(providers) }
        minSdk = 31
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_25)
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
            }
        }

        getByName("jvmSharedMain") {
            dependencies {
                api(project(":kernel:module-api"))
                api(project(":kernel:module-model"))
                api(project(":kernel:scope"))
                // The catalogue's shots, which the gallery is built from.
                implementation(project(":modules:catalogue-api"))
                // What counts as a video, and the player a shot that is one plays in, drawn by its kind.
                implementation(project(":modules:media-api"))
                // A loader's own mark, as the module that brings the loader gives it.
                implementation(project(":engine:launch-api"))
                implementation(project(":kernel:widget-api"))
                implementation(project(":modules:i18n-api"))
                implementation(project(":ui:nx-ui"))
                implementation(project(":ui:ui-layers"))
                implementation(libs.compose.foundation)
                // The kit's buttons still name Material's types in their parameters.
                implementation(libs.compose.material3)
                // The shots, drawn and loaded ahead by the image loader the host sets up.
                implementation("io.coil-kt.coil3:coil-compose:${libs.versions.coil.get()}") { exclude(group = "org.jetbrains.skiko") }
                // Fetching the next shot ahead, through the one request shape every reader ahead uses.
                implementation(project(":artifacts:pictures"))
            }
        }

        getByName("jvmTest") {
            dependencies {
                implementation(kotlin("test"))
                // A gallery drawn off screen in one theme.
                implementation(project(":ui:nx-ui-testing"))
                implementation(project(":look:colour-nx"))
                implementation(compose.desktop.currentOs)
            }
        }
    }
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

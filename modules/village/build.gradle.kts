import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.compose)
    alias(libs.plugins.kotlin.compose.compiler)
    alias(libs.plugins.android.kmp.library)
}

// A village at dusk as a background source: pixel art drawn in a few hundred art pixels and scaled up without
// smoothing, lit by a sun and a moon that follow the clock, dressed for winter in its season, and alive: drifting
// clouds, falling snow, chimney smoke, fireflies, twinkling stars. The launcher's default background.
kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin skips
    // them. Set here, org.gradle.jvm.version matches the JDK 25 modules.
    jvmToolchain(25)

    jvm()
    android {
        namespace = "dev.hivens.village"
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

        getByName("jvmSharedMain") {
            dependencies {
                api(project(":modules:background-api"))
                implementation(project(":ui:pixel-art"))
                // The scene's own sounds, the wind and the snow, played through the composition's sound output.
                implementation(project(":modules:sound-api"))
                api(project(":kernel:module-api"))
                api(project(":kernel:module-model"))
                implementation(libs.compose.foundation)
            }
        }

        getByName("jvmTest") {
            dependencies {
                implementation(project.dependencies.testFixtures(project(":host:toolkit-compose")))
                implementation(kotlin("test"))
                implementation(libs.kotlinx.coroutines.test)
                // The scene drawn off screen to a picture, which needs Skia for this machine.
                implementation(compose.desktop.currentOs)
            }
        }
    }
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

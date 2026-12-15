import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinJvmCompile

// Small 3D. Three layers, bottom-up: render3d rasterises triangles into a
// bitmap, scene3d is the camera / projection / transform / scene-graph on top of
// it, skin3d is the Minecraft-specific rig -- body parts, poses, cape -- and the
// shader that draws it on the GPU, with the rasteriser behind it where there is none.
//
// Depends on nx-ui for one token (LocalStyle, which decides the animation
// multiplier) and on nothing else in-tree. Compose runtime + ui for the
// composable host and the ImageBitmap type; no material3, no client-core.
plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.compose)
    alias(libs.plugins.kotlin.compose.compiler)
    alias(libs.plugins.android.kmp.library)
}

group = "hivens"

// Repositories live in settings.gradle.kts (FAIL_ON_PROJECT_REPOS); no block here.

kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin
    // (java-plugin modules only) skips them; set it here so org.gradle.jvm.version
    // matches the JDK 25 leaf modules instead of falling back to the daemon JVM.
    jvmToolchain(25)
    jvm("desktop")
    android {
        namespace = "dev.hivens.ui.render3d"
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
        getByName("desktopMain").dependsOn(jvmSharedMain)
        getByName("androidMain").dependsOn(jvmSharedMain)

        getByName("commonMain") {
            dependencies {
                implementation(libs.compose.runtime)
                implementation(libs.compose.foundation)
                implementation(libs.compose.ui)
                implementation(libs.kotlinx.coroutines.core)
            }
        }

        getByName("jvmSharedMain") {
            dependencies {
                implementation(project(":ui:nx-ui"))
            }
        }

        getByName("desktopTest") {
            dependencies {
                implementation(project(":look:motion-nx"))
                implementation(kotlin("test"))
                implementation(libs.kotlinx.coroutines.test)
                // Skiko native runtime (current OS) so the render tests can create
                // a Skia surface. Test-only -- the module itself stays free of any
                // compose.desktop dependency.
                implementation(compose.desktop.currentOs)
            }
        }
    }
}

// jvmTarget is also forced project-wide by the root subprojects {} block; set it
// explicitly here too, matching nx-ui, so the module is correct in isolation.
tasks.withType<KotlinJvmCompile>().matching { !it.name.contains("Android") }.configureEach {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_25)
    }
}

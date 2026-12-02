import hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.compose)
    alias(libs.plugins.kotlin.compose.compiler)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.ksp)
}

// The sky as the launcher's navigation, drawn in pixel art over the village: by night the places are stars in
// constellations, by day floating islands. Hovered, a constellation lights up and names itself, an island rises. Its
// panels are ledges the village's snow settles on. Pixel faces bundled: Press Start 2P and Monocraft, both SIL OFL.
kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin skips
    // them. Set here, org.gradle.jvm.version matches the JDK 27 modules.
    jvmToolchain(27)

    jvm()
    android {
        namespace = "hivens.sky"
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
                api(project(":background-api"))
                // The places it leads to come from whatever modules bring them, through the places API.
                implementation(project(":places-api"))
                implementation(project(":pixel-art"))
                // The sky's movements are roles of the motion axis, so the person's look and reduced motion reach them.
                implementation(project(":look:motion-api"))
                // Its presses ask the cursor axis for their pointer, so the person's look decides it.
                implementation(project(":look:cursor-api"))
                // Its presses, pages and letters ask the sound axis for their sound, so the person's look decides it.
                implementation(project(":look:sound-api"))
                implementation(libs.compose.foundation)
            }
        }

        getByName("jvmTest") {
            dependencies {
                implementation(kotlin("test"))
                // The sky drawn off screen to a picture, which needs Skia for this machine.
                implementation(compose.desktop.currentOs)
            }
        }
    }
}

compose.resources {
    packageOfResClass = "hivens.sky.generated.resources"
    generateResClass = always
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

// The host's registry, one per target, under a name of this module's own: two modules emitting
// the processor's default object would collide on the classpath and one would lose its widgets.
dependencies {
    add("kspJvm", project(":widget-processor"))
    add("kspAndroid", project(":widget-processor"))
}

ksp {
    arg("widgetRegistryPackage", "hivens.sky.generated")
    arg("widgetRegistryName", "SkyWidgetRegistry")
}

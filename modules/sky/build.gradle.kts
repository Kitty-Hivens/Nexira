import dev.hivens.android.launcherApi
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
// panels are ledges the village's snow settles on. Its components and faces come from the pixel kit.
kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin skips
    // them. Set here, org.gradle.jvm.version matches the JDK 25 modules.
    jvmToolchain(25)

    jvm()
    android {
        namespace = "dev.hivens.sky"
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
                // The pixel kit: its components, faces and sounds, and through it the background, motion, cursor and
                // sound APIs the sky asks of.
                api(project(":ui:pixel-ui"))
                // The places it leads to come from whatever modules bring them, through the places API.
                implementation(project(":kernel:widget-api"))
                implementation(project(":modules:places-api"))
                implementation(libs.compose.foundation)
            }
        }

        getByName("jvmTest") {
            dependencies {
                implementation(project.dependencies.testFixtures(project(":host:toolkit-compose")))
                implementation(kotlin("test"))
                // The sky drawn off screen to a picture, which needs Skia for this machine.
                implementation(compose.desktop.currentOs)
            }
        }
    }
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

// The host's registry, one per target, under a name of this module's own: two modules emitting
// the processor's default object would collide on the classpath and one would lose its widgets.
dependencies {
    add("kspJvm", project(":kernel:widget-processor"))
    add("kspAndroid", project(":kernel:widget-processor"))
}

ksp {
    arg("widgetRegistryPackage", "dev.hivens.sky.generated")
    arg("widgetRegistryName", "SkyWidgetRegistry")
}

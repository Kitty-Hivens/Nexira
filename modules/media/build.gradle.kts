import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.compose)
    alias(libs.plugins.kotlin.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.ksp)
}

// The media module: it answers the media API, plays a video in place or over the window with skinema, and fetches what
// it plays through its own library, client-media, into the launcher's data directory, which the host offers it with the
// engine's transfers. The player is the desktop's alone: a phone hands a video to the app the person watches video in.
kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin skips
    // them. Set here, org.gradle.jvm.version matches the JDK 27 modules.
    jvmToolchain(27)

    jvm()
    android {
        namespace = "dev.hivens.media.player"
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
                implementation(project(":artifacts:transfers"))
                api(project(":kernel:widget-api"))
                api(project(":modules:media-api"))
                // Where a video's sound leaves: the contract alone, so this module names no backend
                // and a build with no provider has its players open their own lines.
                implementation(project(":host:audio-api"))
                // Its own library: what fetches a video file or a service's page into the cache it plays from.
                implementation(project(":engine:client-media"))
                // Whether skinema may decode, which boot recovery switches off.
                implementation(project(":engine:client-playback"))
                // Where the launcher keeps its files, which the host offers it.
                implementation(project(":engine:client-launcher"))
                implementation(project(":modules:i18n-api"))
                implementation(project(":ui:nx-ui"))
                // The window's layer the video opens in over everything.
                implementation(project(":ui:ui-layers"))
                implementation(libs.compose.foundation)
                // The kit's buttons still name Material's types in their parameters.
                implementation(libs.compose.material3)
                implementation(libs.kotlinx.serialization.json)
                implementation(libs.slf4j.api)
                implementation("io.coil-kt.coil3:coil-compose:${libs.versions.coil.get()}") { exclude(group = "org.jetbrains.skiko") }
            }
        }

        getByName("jvmMain") {
            dependencies {
                implementation(libs.skinema.compose)
            }
        }

        getByName("jvmTest") {
            dependencies {
                implementation(kotlin("test"))
                implementation(libs.kotlinx.coroutines.test)
                // The fetch's readout drawn in one theme, in the module's own words.
                implementation(project(":ui:nx-ui-testing"))
                implementation(project(":look:colour-nx"))
                implementation(project(":modules:i18n"))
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
    arg("widgetRegistryPackage", "dev.hivens.media.player.generated")
    arg("widgetRegistryName", "MediaWidgetRegistry")
}

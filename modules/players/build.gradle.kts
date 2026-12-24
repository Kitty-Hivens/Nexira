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

// The music players drawn with the kit: the player widgets and the small control, over the one player whatever plays
// sound where the launcher runs answers. The kinds that draw a track's envelope decode it with skinema and are the
// desktop's alone. Where the picked tracks are copied is the launcher's data directory, which the host offers it.
kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin skips
    // them. Set here, org.gradle.jvm.version matches the JDK 25 modules.
    jvmToolchain(25)

    jvm()
    android {
        namespace = "dev.hivens.players"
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
                api(project(":kernel:widget-api"))
                implementation(project(":modules:file-picker-api"))
                // The channel every widget reads and drives.
                implementation(project(":modules:player-api"))
                // A track's cover.
                implementation(project(":modules:raster-api"))
                implementation(project(":artifacts:raster-image"))
                // Where a picked track with no path of its own is copied.
                implementation(project(":modules:i18n-api"))
                implementation(project(":engine:client-launcher"))
                // The colour a cover seeds a card with.
                implementation(project(":look:colour-nx-api"))
                implementation(project(":ui:nx-ui"))
                implementation(libs.compose.foundation)
                // The kit's buttons still name Material's types in their parameters.
                implementation(libs.compose.material3)
                implementation(libs.kotlinx.serialization.json)
            }
        }

        getByName("jvmMain") {
            dependencies {
                // A track's envelope, decoded from end to end.
                implementation(libs.skinema.compose)
                implementation(project(":host:audio-skinema"))
                implementation(libs.slf4j.api)
            }
        }

        getByName("jvmTest") {
            dependencies {
                implementation(kotlin("test"))
                implementation(libs.kotlinx.coroutines.test)
                // A card drawn in one theme, in the players' own words.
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
    arg("widgetRegistryPackage", "dev.hivens.players.generated")
    arg("widgetRegistryName", "PlayersWidgetRegistry")
}

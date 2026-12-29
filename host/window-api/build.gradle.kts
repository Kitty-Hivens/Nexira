import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.abi.ExperimentalAbiValidation

plugins {
    id("nexira.module")
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
}

// A window as a thing that is held and commanded, which is the other half of what the platform reports. Says nothing
// about what is drawn in a window: that is the drawing target's contract and the scene's, each with its own provider.
kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin skips
    // them. Set here, org.gradle.jvm.version matches the JDK 25 modules.
    jvmToolchain(25)

    // A provider is compiled against this and refused by its version when it changes,
    // so every change to the public surface has to show in the dump in api/.
    @OptIn(ExperimentalAbiValidation::class)
    abiValidation()

    jvm()
    android {
        namespace = "dev.hivens.window.api"
        compileSdk { launcherApi(providers) }
        minSdk = 31
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_25)
        }
    }

    sourceSets {
        // The contract sits here rather than in commonMain: it finds its own provider as a service, and that lookup
        // is the JVM's. Both hosts share the source set, since Android has the same lookup.
        val jvmSharedMain = create("jvmSharedMain") {
            dependsOn(getByName("commonMain"))
        }
        getByName("jvmMain").dependsOn(jvmSharedMain)
        getByName("androidMain").dependsOn(jvmSharedMain)

        getByName("commonMain") {
            dependencies {
                // The handle a window is known by and how it stands are the platform's words, and a window's state
                // is a flow its holder watches. Nothing else: no widget kernel, no Compose.
                api(project(":host:platform-api"))
            }
        }

        getByName("jvmTest") {
            dependencies {
                implementation(kotlin("test"))
            }
        }
    }
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

// What this module says about itself, written into its artifact so a loader that never saw this
// project can read what it answers to and what it needs. See nexira.module.
module {
    id = "nexira.window.api"
    provides("nexira.window.api" to "2.0")
    requires("nexira.platform.api" to "1.0")
}

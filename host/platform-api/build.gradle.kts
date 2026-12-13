import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.abi.ExperimentalAbiValidation

plugins {
    id("nexira.module")
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
}

// The lowest contract the launcher has: one machine's windowing system, as the thing that owns the thread, pumps the
// events and hands out frames. Everything that draws stands on it, the widget kernel included, so it depends on
// nothing of ours. A provider answers it with SDL, and a second one could answer it with anything else.
kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin skips
    // them. Set here, org.gradle.jvm.version matches the JDK 27 modules.
    jvmToolchain(27)

    // A provider is compiled against this and refused by its version when it changes,
    // so every change to the public surface has to show in the dump in api/.
    @OptIn(ExperimentalAbiValidation::class)
    abiValidation()

    jvm()
    android {
        namespace = "dev.hivens.platform.api"
        compileSdk { launcherApi(providers) }
        minSdk = 31
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_25)
        }
    }

    sourceSets {
        // The contract itself sits here rather than in commonMain: it finds its own provider as a service, and that
        // lookup is the JVM's. Both hosts share the source set, since Android has the same lookup.
        val jvmSharedMain = create("jvmSharedMain") {
            dependsOn(getByName("commonMain"))
        }
        getByName("jvmMain").dependsOn(jvmSharedMain)
        getByName("androidMain").dependsOn(jvmSharedMain)

        getByName("commonMain") {
            dependencies {
                // The main-thread dispatcher this hands out is a coroutine dispatcher, and nothing else is needed:
                // no widget kernel, no Compose, no launcher type.
                api(libs.kotlinx.coroutines.core)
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
    id = "nexira.platform.api"
    provides("nexira.platform.api" to "1.3")
}

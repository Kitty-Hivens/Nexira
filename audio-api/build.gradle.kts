import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.abi.ExperimentalAbiValidation

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
}

// What a module compiles against to send decoded sound out of the launcher: a stream of its own at
// the depth it asks for, under the launcher's name in the system mixer. The contract alone, with no
// backend in it, answered by whichever provider an assembly names.
//
// It is deliberately not the clip API next to it. A clip is a finished sound held in memory and
// mixed with every other module's into one stream; this is a decoder pushing samples as it makes
// them, on a line of its own, because the rate that line drains is the clock its player runs on.
// Mixing a decoder in with the clips would take its timing away and drift the picture off the sound.
kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin skips
    // them. Set here, org.gradle.jvm.version matches the JDK 27 modules.
    jvmToolchain(27)

    // A module jar is compiled against this and refused by its version when it
    // changes, so every change to the public surface has to show in the dump in api/.
    @OptIn(ExperimentalAbiValidation::class)
    abiValidation()

    jvm()
    android {
        namespace = "dev.hivens.audio.api"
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
                // The API's own version, which a manifest names it by.
                api(project(":module-model"))
            }
        }

        getByName("jvmSharedMain") {
            dependencies {
                // api, not implementation: what a caller is handed IS skinema's sink, so every
                // caller names the type. Wrapping it would add an adapter per provider for nothing.
                api(libs.skinema.core)
                // The key the output is read through, and the level it lives at.
                api(project(":scope"))
                api(project(":services"))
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
    // What a module build stamps into its manifest, for the test that holds it equal
    // to AudioApi.VERSION.
    systemProperty("nexira.audioApi", providers.gradleProperty("nexira.audioApi").get())
}

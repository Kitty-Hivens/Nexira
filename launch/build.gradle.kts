import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
}

// Starting a game and following it, as a part of its own.
//
// What is here so far is the vocabulary: where a launch stands, why one cannot start, what went wrong, what work
// holds an instance while its files are rewritten, and the handle a running game is held by. No localized text and
// no Compose: a stage is a code and a failure is a case, and whoever shows one resolves it against its own words.
// The handle is why this is not an API artifact: a running process is behaviour, and an API carries none.
//
// The machinery follows: the controller, the game host, the command built for the JVM, the natives, and the
// provisioning of the runtime a loader resolves. Once it is here this becomes a module with an API and keys of its
// own, and what a pack launch looks like moves out of the packs API into it. Until then it is an ordinary project
// the engine and the packs both depend on, which is what the vocabulary already was inside the engine.
kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin skips them; set it here so
    // org.gradle.jvm.version matches the JDK 27 modules.
    jvmToolchain(27)
    jvm()
    android {
        namespace = "dev.hivens.launch"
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
                // api, not implementation: which instances are busy and where a launch stands are published as
                // StateFlows, so a caller sees the type.
                api(libs.kotlinx.coroutines.core)
            }
        }

        getByName("jvmTest") {
            dependencies {
                implementation(kotlin("test"))
                implementation(libs.kotlinx.coroutines.test)
            }
        }
    }
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

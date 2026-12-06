import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.android.kmp.library)
}

// What the game's JVM is started with: the flags, and how large its heap is.
//
// The flag half is a model of the choices rather than a string: a collector and its knobs, the class archive,
// the JIT, the page and NUMA flags, a flight recording. It composes the argument list and reads one back, so
// a person's own flags survive a round trip through the editor instead of being replaced by the preset. The
// presets carry their own prose, because somebody picking one is entitled to learn why.
//
// The heap half derives the next launch's ceiling from what the last ones actually did, over the summary the
// profiler agent leaves behind. It is pure arithmetic, so it is tested rather than argued about: a heap that
// never filled reports a peak far under what the pack would use if asked, and reading that as the answer walks
// the heap down every session.
//
// It owns no subject: the launch builds the arguments, a pack's settings page edits them, and neither owns
// what a JVM flag is. It came out of `client-core`, where the page that edits the flags depended on the engine
// to name them.
kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin skips them; set it here so
    // org.gradle.jvm.version matches the JDK 27 modules.
    jvmToolchain(27)
    jvm()
    android {
        namespace = "dev.hivens.jvm"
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
                // The flag set is stored with an instance and the session summary is read back from a file
                // the agent wrote, so both are serializable.
                implementation(libs.kotlinx.serialization.json)
                // A class-archive mode without a path produces no flag, which is said rather than thrown:
                // the launch is not worth failing over a preset that promises an archive it cannot write.
                implementation(libs.slf4j.api)
            }
        }

        getByName("jvmTest") {
            dependencies {
                implementation(kotlin("test"))
                // The agent's file is read as JSON, and the test holds the field names to what it writes.
                implementation(libs.kotlinx.serialization.json)
            }
        }
    }
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

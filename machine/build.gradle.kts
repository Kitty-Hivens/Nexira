import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
}

// What machine this is, on every axis anybody here asks about.
//
// Which OS family and which CPU architecture, each folded once from the many spellings the property can
// carry, and each carrying the token the services that ship binaries name it by. Which C library the process
// actually loaded, read from its own memory map rather than from what lies on disk, because that is what
// decides whether a native build made for another one starts at all. How much RAM there is and how much of it
// a game may count on. How many cores and threads, how fast they clock, how much swap. What runtime the
// process sits on, read once, since a phone's answers come from somewhere else than a desktop's.
//
// It owns no subject: the launch, the runtime download, the diagnostics, the update and the pages that show a
// RAM slider all ask what machine this is, and none of them owns the answer. It came out of `client-core`,
// where the one classifier existed so each caller would stop running its own ladder over `os.name`, and where
// asking the size of the machine cost a dependency on the engine.
kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin skips them; set it here so
    // org.gradle.jvm.version matches the JDK 27 modules.
    jvmToolchain(27)
    jvm()
    android {
        namespace = "dev.hivens.machine"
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
                // A read the platform refuses is an answer rather than a failure, so it is logged and the
                // value reads as unknown.
                implementation(libs.slf4j.api)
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

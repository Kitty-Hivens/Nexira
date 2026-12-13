import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
}

// The mixer every module's sounds are played through: one stream of the launcher's own, made on a thread of its
// own from every clip that is playing, at the person's volume and quiet where the host hushes it. Where that
// stream goes is not this module's business: it asks the audio contract for one and writes to what it is given,
// so there is a single connection to the sound server for the process and a single row in a volume panel, and
// every platform a provider answers the contract on plays without a line of code here.
kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin skips
    // them. Set here, org.gradle.jvm.version matches the JDK 27 modules.
    jvmToolchain(27)

    jvm()
    android {
        namespace = "dev.hivens.sound"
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
                api(project(":modules:sound-api"))
                // Where the mixed stream leaves, as a contract. The mixer names no backend and ships none:
                // what it writes to is whichever provider the assembly brought. api, because the output is
                // what a caller hands in.
                api(project(":host:audio-api"))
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

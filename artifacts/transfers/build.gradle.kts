import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.android.kmp.library)
}

// Fetching a file over HTTP and proving it is the right one.
//
// Resume from what is already on disk, a block map and a journal so an interrupted transfer carries on
// where it stopped, mirrors tried after a source has exhausted its retries rather than instead of them,
// a digest to prove the result, repair of the blocks that are wrong rather than the whole file, retries
// decided by the response's status rather than by its message, a stall noticed and acted on, and a gate
// that adapts how many run at once.
//
// It owns no subject in the launcher: the packs, the update, the sources, the media and the runtime all
// fetch files, and none of them owns fetching. So it is an artifact they depend on, the same shape as the
// files it writes through. It came out of `client-core`, where anything that wanted a download had to
// depend on the engine to get one, which is why a third catalogue source from a jar can list packs and
// cannot install them.
kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin skips them.
    jvmToolchain(25)
    jvm()
    android {
        namespace = "dev.hivens.transfer"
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
                // api (not implementation): which client a transfer goes out on is on its public surface.
                api(project(":artifacts:http"))
                // The staging file, its journal and the atomic rename that publishes the result.
                implementation(project(":artifacts:files"))
                api(libs.ktor.client.core)
                implementation(libs.kotlinx.coroutines.core)
                // A journal is written as JSON so an interrupted transfer is resumable across a restart.
                implementation(libs.kotlinx.serialization.json)
                implementation(libs.slf4j.api)
            }
        }

        getByName("jvmTest") {
            dependencies {
                implementation(kotlin("test"))
                implementation(libs.ktor.client.mock)
                // One test opens a real socket against a server it starts itself, to prove a stall is
                // noticed: a mock engine cannot stop sending bytes halfway.
                implementation(libs.ktor.client.okhttp)
                implementation(libs.kotlinx.coroutines.test)
            }
        }
    }
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

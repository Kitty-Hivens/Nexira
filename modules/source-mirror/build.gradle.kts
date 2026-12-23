import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
}

// The Hivens mirror as a source of the catalogue: its listing, its own packs and its
// community's, a pack's page and its builds, in the catalogue API's plain values. It
// brings them as a PackSource contribution, so a document that does not name it lists
// nothing from the mirror. Compiled into the application and handed to the host as a
// CompiledModule.
//
// It also brings what the mirror does to the packs it installs, on what its pack source
// opens: a build synced from its manifest, updates, reattach and repair against the
// manifests it publishes per build, and the pack's cover. It reads the mirror through
// the engine's client (client-launcher), which the launch, the content tab and the pack
// screens still share with it, and never knows the catalogue module, app or another
// source. Nothing compiles against it, so it has no API artifact of its own: the catalogue
// finds it by its contribution, and the engine installs, updates and reattaches through
// the same contract.
kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin skips
    // them. Set here, org.gradle.jvm.version matches the JDK 25 modules.
    jvmToolchain(25)

    jvm()
    android {
        namespace = "dev.hivens.source.mirror"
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
                implementation(project(":artifacts:transfers"))
                implementation(project(":artifacts:http"))
                implementation(project(":artifacts:cache"))
                implementation(project(":modules:catalogue-api"))
                implementation(project(":kernel:module-api"))
                implementation(project(":kernel:module-model"))
                implementation(project(":kernel:scope"))
                implementation(project(":kernel:services"))
                implementation(project(":engine:launch"))
                implementation(project(":engine:client-core"))
                implementation(project(":engine:client-launcher"))
                implementation(libs.slf4j.api)
            }
        }

        getByName("jvmTest") {
            dependencies {
                implementation(kotlin("test"))
                // The size service these tests build leaves its clock at the default, which names the type.
                implementation(project(":artifacts:clock"))
                // A runtime the tests ask for leaves its libc at the default, which names the type.
                implementation(project(":artifacts:machine"))
                implementation(libs.kotlinx.coroutines.test)
                implementation(libs.kotlinx.serialization.json)
                // The mirror's answers are served by a mock engine under the engine's HTTP client.
                implementation(libs.ktor.client.core)
                implementation(libs.ktor.client.mock)
                // The engine's transfers over the mock engine, for an install and an update run end to end.
                implementation(project(":engine:client-core-testing"))
                // What installs and updates a source's packs, run over the source under test.
                implementation(project(":modules:packs"))
            }
        }
    }
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

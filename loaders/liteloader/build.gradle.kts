import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    // The index LiteLoader publishes its builds in, and what is kept of a build once resolved.
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.android.kmp.library)
}

// LiteLoader as a mod loader of the launcher: where its builds are, what each needs, and the tweaker the game
// starts through. It brings one loader as a contribution of the launch API's loader contract, which a third party
// adds a loader the same way. Compiled into the application and handed to the host as a CompiledModule, so a
// build without it cannot install LiteLoader and says so.
//
// It depends on the launch API and nothing of the launcher: what reads its upstream, what keeps what was read and
// where the files land are all handed to it when it is opened. Nothing compiles against it, so it has no API
// artifact of its own.
kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin skips
    // them. Set here, org.gradle.jvm.version matches the JDK 25 modules.
    jvmToolchain(25)

    jvm()
    android {
        namespace = "dev.hivens.loader.liteloader"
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
                implementation(project(":engine:launch-api"))
                implementation(project(":loaders:kit"))
                implementation(libs.kotlinx.coroutines.core)
                implementation(libs.kotlinx.serialization.json)
                implementation(libs.slf4j.api)
            }
        }

        getByName("jvmTest") {
            dependencies {
                implementation(kotlin("test"))
                implementation(libs.kotlinx.coroutines.test)
                implementation(libs.kotlinx.serialization.json)
                // The loader is stood up on what the launcher itself opens it with, over a mock engine: the
                // channel and the kept folder under test are the ones it will be handed.
                implementation(project(":engine:launch"))
                implementation(project(":artifacts:http"))
                // The engine the launcher stages a whole file through, which the setup under test is built on.
                implementation(project(":artifacts:transfers"))
                implementation(libs.ktor.client.core)
                implementation(libs.ktor.client.mock)
                implementation(project(":engine:client-core-testing"))
            }
        }
    }
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

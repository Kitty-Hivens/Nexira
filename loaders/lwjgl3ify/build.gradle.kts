import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    // The profile its meta service or its installer answers with, and what is kept of one once resolved.
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.android.kmp.library)
}

// lwjgl3ify as a mod loader of the launcher: Minecraft 1.7.10 modernised onto LWJGL3 and a current Java, through
// RetroFuturaBootstrap. Unlike Cleanroom it ships a modern argument profile although the game is 1.7.10, and like
// it, it swaps LWJGL, which the loader contract carries. It brings one loader as a contribution of that contract,
// so a document that does not name it cannot install lwjgl3ify and says so.
//
// It depends on the launch API and the loader kit, and nothing of the launcher. Nothing compiles against it, so it
// has no API artifact of its own.
kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin skips
    // them. Set here, org.gradle.jvm.version matches the JDK 25 modules.
    jvmToolchain(25)

    jvm()
    android {
        namespace = "dev.hivens.loader.lwjgl3ify"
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
                implementation(project(":artifacts:machine"))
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

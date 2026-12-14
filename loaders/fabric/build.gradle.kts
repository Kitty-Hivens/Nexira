import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    // The profile its meta service or its installer answers with, and what is kept of one once resolved.
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.android.kmp.library)
}

// Fabric, Quilt and Legacy Fabric as mod loaders of the launcher. All three answer a meta service with a ready
// launch profile and patch nothing, so one resolver serves them and only the meta URL and the name differ. It
// brings the three as contributions of the launch API's loader contract, so a document that names none of them
// cannot install any, and says so.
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
        namespace = "dev.hivens.loader.fabric"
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

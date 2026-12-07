import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
}

// The packs and launch module: answers the keys :packs-api names, over the launcher's
// engine. It brings them through the widget kernel's key contribution, the way a
// module jar does, so a document that does not name it has none of them. Compiled
// into the application for now and handed to the host as a CompiledModule.
//
// It knows the engine (client-core, client-launcher, client-auth) and the kernel, and
// never app: what it needs from the application around it, the launch notices,
// comes in through PacksHost, which the host implements. Who a launch runs as is the
// accounts module's, read through the service it keeps for the modules that use its API.
// A catalogue pack is installed from the source that lists it, as the catalogue module
// opened it and hands it to the modules that use the catalogue API, by its contract.
kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin skips
    // them. Set here, org.gradle.jvm.version matches the JDK 27 modules.
    jvmToolchain(27)

    jvm()
    android {
        namespace = "dev.hivens.packs"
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
                implementation(project(":transfers"))
                api(project(":packs-api"))
                // The package a pack's record carries, which this module publishes to a jar that reads one.
                implementation(project(":file-manifest"))
                api(project(":widget-api"))
                implementation(project(":accounts"))
                // What a pack is installed from: the sources the catalogue lists from.
                implementation(project(":catalogue-api"))
                implementation(project(":launch"))
                api(project(":launch-api"))
                implementation(project(":client-core"))
                implementation(project(":client-launcher"))
                implementation(project(":client-auth"))
                implementation(libs.slf4j.api)
            }
        }

        getByName("jvmTest") {
            dependencies {
                implementation(kotlin("test"))
                // The size service these tests build leaves its clock at the default, which names the type.
                implementation(project(":clock"))
                implementation(libs.kotlinx.coroutines.test)
                // The launch controller stands behind the pack actions and is not what a reattach test is about.
                implementation(libs.mockk)
                // The teardown that stops a test's coroutines before its folder is deleted.
                implementation(project(":client-core-testing"))
            }
        }
    }
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

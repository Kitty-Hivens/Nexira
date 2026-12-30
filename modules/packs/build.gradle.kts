import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
}

// The packs and launch module: answers the keys :packs-api names, over the launcher's
// engine. It brings them through the widget kernel's key contribution, the way a
// module jar does, so a build without it has none of them. Compiled
// into the application for now and handed to the host as a CompiledModule.
//
// Installs, updates, repairs, detaches and deletes are its own services, and so is what a
// pack's source is asked. It knows the engine (client-core, client-launcher)
// for what a pack's files are changed with, and the kernel, and never app: what it needs
// from the application around it, the launch notices, comes in through PacksHost, which
// the host implements. Who a launch runs as is asked
// of the accounts by account-sessions-api.
// A catalogue pack is installed from the source that lists it, as the catalogue module
// opened it and hands it to the modules that use the catalogue API, by its contract.
kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin skips
    // them. Set here, org.gradle.jvm.version matches the JDK 25 modules.
    jvmToolchain(25)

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
                implementation(project(":artifacts:transfers"))
                implementation(project(":artifacts:files"))
                implementation(project(":artifacts:clock"))
                api(project(":modules:packs-api"))
                // The package a pack's record carries, which this module publishes to a jar that reads one.
                implementation(project(":artifacts:file-manifest"))
                api(project(":kernel:widget-api"))
                implementation(project(":modules:file-picker-api"))
                // Who a game is started as, and what a widget reads of the accounts.
                implementation(project(":modules:account-sessions-api"))
                implementation(project(":modules:accounts-api"))
                // The list of what the launcher is doing, which this module tells of its work.
                implementation(project(":modules:activity-api"))
                // What a pack is installed from: the sources the catalogue lists from.
                implementation(project(":modules:catalogue-api"))
                // Where the end of an install or an update is posted, in the person's language.
                implementation(project(":modules:notices-api"))
                // The builds page, which the button of a waiting update opens.
                implementation(project(":pages:pack-versions-page-api"))
                implementation(project(":pages:profile-page-api"))
                // The console, which the button of a failed launch shows.
                implementation(project(":modules:console-api"))
                implementation(project(":modules:i18n-api"))
                implementation(project(":modules:system-api"))
                implementation(project(":engine:launch"))
                api(project(":engine:launch-api"))
                implementation(project(":engine:client-core"))
                implementation(project(":modules:app-files-api"))
                implementation(project(":engine:client-launcher"))
                implementation(project(":engine:pack-apply"))
                implementation(project(":engine:pack-content"))
                implementation(libs.kotlinx.serialization.json)
                implementation(libs.slf4j.api)
            }
        }

        getByName("jvmTest") {
            dependencies {
                implementation(kotlin("test"))
                // The strings of the notices, read in each language.
                implementation(project(":modules:i18n"))
                implementation(libs.kotlinx.coroutines.test)
                // The launch controller stands behind the pack actions and is not what a reattach test is about.
                implementation(libs.mockk)
                // The teardown that stops a test's coroutines before its folder is deleted.
                implementation(project(":engine:client-core-testing"))
            }
        }
    }
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

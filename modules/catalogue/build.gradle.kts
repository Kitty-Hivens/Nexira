import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
}

// The catalogue module: answers the keys :catalogue-api names, over the sources the
// modules bring, which it takes as contributions of the API's source contract and names
// none of, and over the launcher's engine for what is not a source's yet, the project and
// build pages. What puts a project into a pack is the pack content module's. It brings its keys through
// the widget kernel's key contribution, the way a module jar does, so a document that does
// not name it has none of them. Compiled into the application for now and handed to the
// host as a CompiledModule.
//
// It knows the engine (client-core, client-launcher) and the kernel, and never app
// or a source module: what a person reads is put into words by the widgets, and the module
// hands them plain data. Installing a whole pack is the packs module's command, which a
// widget fires with the build a pack page names.
kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin skips
    // them. Set here, org.gradle.jvm.version matches the JDK 25 modules.
    jvmToolchain(25)

    jvm()
    android {
        namespace = "dev.hivens.catalogue"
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
                api(project(":modules:catalogue-api"))
                api(project(":kernel:module-api"))
                api(project(":kernel:module-model"))
                api(project(":kernel:scope"))
                api(project(":kernel:services"))
                implementation(project(":engine:launch"))
                implementation(project(":engine:client-core"))
                implementation(project(":modules:app-files-api"))
                // What puts a project into a pack.
                api(project(":modules:pack-mods-api"))
                implementation(project(":engine:client-launcher"))
                implementation(project(":engine:pack-content"))
                implementation(project(":engine:pack-scan"))
                // The addresses of pictures are kept on disk.
                implementation(libs.kotlinx.serialization.json)
                implementation(libs.slf4j.api)
            }
        }

        getByName("jvmTest") {
            dependencies {
                implementation(kotlin("test"))
                implementation(libs.kotlinx.coroutines.test)
                // Where the application keeps its files, which the catalogue asks the class path for, under its name.
                runtimeOnly(project(":modules:app-files"))
                runtimeOnly(project(":modules:app-information"))
                // An offline catalogue client is stood up over the engine's HTTP type.
                implementation(libs.ktor.client.core)
                // A source of the test's own installs and updates over a mock engine.
                implementation(libs.ktor.client.mock)
                // The size service the install test builds leaves its clock at the default, which names the type.
                implementation(project(":artifacts:clock"))
                // A runtime the tests ask for leaves its libc at the default, which names the type.
                implementation(project(":artifacts:machine"))
                implementation(project(":engine:client-core-testing"))
                // A source of the test's own that publishes archives installs them by Modrinth's format.
                implementation(project(":modules:source-modrinth"))
                // What installs and updates a source's packs, run over the source under test.
                implementation(project(":modules:packs"))
            }
        }
    }
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

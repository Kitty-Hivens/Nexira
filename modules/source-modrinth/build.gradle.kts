import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.android.kmp.library)
}

// Modrinth as a source of the catalogue: its modpacks as a pack source (a pack's page
// and its builds), and its project search for mods, resource packs, shaders and modpacks
// with the lists the filters are built from, in the catalogue API's plain values. It
// brings them as PackSource and ProjectSearchSource contributions, so a document that
// does not name it searches nothing on Modrinth. Compiled into the application and
// handed to the host as a CompiledModule.
//
// It also brings what Modrinth does to the packs it installs, on what its pack source
// opens: a build's .mrpack installed, updates and reattach over Modrinth's version list, and
// the project's cover. The .mrpack is a format of a pack as well, so one is imported from a
// file too. Its client, its installer and its updater are its own. It never knows the
// catalogue module, app or another source. Nothing compiles against it, so it has
// no API artifact of its own.
kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin skips
    // them. Set here, org.gradle.jvm.version matches the JDK 25 modules.
    jvmToolchain(25)

    jvm()
    android {
        namespace = "dev.hivens.source.modrinth"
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
                implementation(project(":artifacts:files"))
                implementation(project(":artifacts:cache"))
                implementation(project(":artifacts:file-manifest"))
                implementation(project(":modules:packs-api"))
                implementation(project(":modules:catalogue-api"))
                implementation(project(":kernel:module-api"))
                implementation(project(":kernel:module-model"))
                implementation(project(":kernel:scope"))
                implementation(project(":kernel:services"))
                implementation(project(":engine:launch"))
                implementation(project(":engine:client-core"))
                implementation(project(":modules:app-files-api"))
                implementation(project(":engine:client-launcher"))
                implementation(project(":engine:pack-apply"))
                implementation(project(":engine:pack-content"))
                implementation(libs.ktor.client.core)
                implementation(libs.kotlinx.serialization.json)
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
                // Modrinth's answers are served by a mock engine under the engine's HTTP client.
                implementation(libs.ktor.client.core)
                implementation(libs.ktor.client.mock)
                implementation(libs.kotlinx.serialization.json)
                implementation(libs.mockk)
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

import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.abi.ExperimentalAbiValidation

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
}

// What another module compiles against to put a project of a source into a pack. It names the builds as the catalogue's
// API does and no type of the launcher. The module that answers is :modules:pack-mods.
kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin skips
    // them. Set here, org.gradle.jvm.version matches the JDK 25 modules.
    jvmToolchain(25)

    // A module jar is compiled against this and refused by its version when it
    // changes, so every change to the public surface has to show in the dump in api/.
    @OptIn(ExperimentalAbiValidation::class)
    abiValidation()

    jvm()
    android {
        namespace = "dev.hivens.pack.mods.api"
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
                api(project(":kernel:module-model"))
                // The builds of a source's projects, and why an install left one out.
                api(project(":modules:catalogue-api"))
                // The record of a pack and what its build holds.
                api(project(":modules:packs-api"))
                // A file the person picked, which is copied into a pack.
                api(project(":modules:file-picker-api"))
                api(project(":kernel:scope"))
                api(libs.kotlinx.coroutines.core)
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
    // What a module build stamps into its manifest, for the test that holds it equal
    // to PackModsApi.VERSION.
    systemProperty("nexira.packModsApi", providers.gradleProperty("nexira.packModsApi").get())
}

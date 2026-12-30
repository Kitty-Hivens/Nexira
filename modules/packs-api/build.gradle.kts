import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.abi.ExperimentalAbiValidation

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    // A pack's record is kept as json, and the record is published here.
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.android.kmp.library)
}

// What another module compiles against to reach the packs module. Two parts, and a module needs only the one
// it is for.
//
// The keys: the key ids as constants, the typed keys and the plain data they carry, a pack as a widget reads
// one among it. No Compose and no launcher type, so a widget module needs this and the widget kernel and
// nothing else.
//
// The record: a pack as the launcher keeps it on disk, which is a different shape from the one a widget reads
// and is for a different reader. A module that brings a source does the work on the packs it installed, and
// every one of those operations takes the record, so the record is already the contract between the subject
// and its sources and publishing it is what lets a source arrive as a jar.
//
// The module that answers the keys and holds the records is :packs.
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
        namespace = "dev.hivens.packs.api"
        compileSdk { launcherApi(providers) }
        minSdk = 31
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_25)
        }
    }

    sourceSets {
        getByName("commonMain") {
            dependencies {
                api(project(":kernel:scope"))
            }
        }

        val jvmSharedMain = create("jvmSharedMain") {
            dependsOn(getByName("commonMain"))
        }
        getByName("jvmMain").dependsOn(jvmSharedMain)
        getByName("androidMain").dependsOn(jvmSharedMain)

        getByName("jvmSharedMain") {
            dependencies {
                // api, not implementation: a record carries the baseline an install laid down, so a caller
                // of the work contracts sees the type.
                api(project(":artifacts:file-manifest"))
                // api: a format of a pack is a contribution.
                api(project(":kernel:module-api"))
                implementation(libs.kotlinx.serialization.json)
            }
        }

        getByName("jvmTest") {
            dependencies {
                implementation(kotlin("test"))
                implementation(libs.kotlinx.serialization.json)
            }
        }
    }
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    // What a module build stamps into its manifest, for the test that holds it equal
    // to PacksApi.VERSION.
    systemProperty("nexira.packsApi", providers.gradleProperty("nexira.packsApi").get())
}

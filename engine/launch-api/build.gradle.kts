import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.abi.ExperimentalAbiValidation

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    // A loader's profile and the version manifests it is derived from are read with it, and what a loader keeps
    // for a named version is written with it.
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.android.kmp.library)
}

// What another module compiles against to reach the launch. Two parts, and a module needs only the one it is
// for.
//
// The keys: where the launch the launcher runs is, and what a game is launched with by default, as plain data. No
// Compose and no launcher type, so a widget module needs this and the widget kernel and nothing else.
//
// The loaders: what a module brings a mod loader as, what it answers with, and what the launch offers it to do
// that with. A loader reads its own upstream and says what the launch is to place; it downloads nothing, keeps
// nothing of its own and carries no network, so a loader module needs this, the Mojang format in it, and
// whichever artifacts its own parsing wants.
//
// The module that answers both is :launch.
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
        namespace = "dev.hivens.launch.api"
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

        // The loader contract names a Path and a Json, so it is not common code. Both platforms answer it.
        val jvmSharedMain = create("jvmSharedMain") {
            dependsOn(getByName("commonMain"))
        }
        getByName("jvmMain").dependsOn(jvmSharedMain)
        getByName("androidMain").dependsOn(jvmSharedMain)

        getByName("jvmSharedMain") {
            dependencies {
                // api, not implementation: a loader's profile is parsed from json whose argument block stays a
                // JsonElement until the rules are applied, so a caller sees the type.
                api(libs.kotlinx.serialization.json)
                // The command that changes the defaults carries a change of a settings domain.
                api(project(":kernel:services"))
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
    // to PacksApi.VERSION.
    systemProperty("nexira.launchApi", providers.gradleProperty("nexira.launchApi").get())
}

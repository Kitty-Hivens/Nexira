import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.abi.ExperimentalAbiValidation

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.compose)
    alias(libs.plugins.kotlin.compose.compiler)
    alias(libs.plugins.android.kmp.library)
}

// What another module compiles against to read and change the wallpaper: its settings and the command that
// changes them, and where a picked wallpaper is taken in, which needs the file picker's picked file and so
// lives in the JVM source set. No launcher type.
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
        namespace = "dev.hivens.background.api"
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

        getByName("commonMain") {
            dependencies {
                api(project(":kernel:module-model"))
                // The settings are serializable, and the serializer is public with them.
                api(libs.kotlinx.serialization.json)
            }
        }

        getByName("jvmSharedMain") {
            dependencies {
                api(project(":kernel:module-api"))
                api(project(":kernel:scope"))
                api(project(":kernel:services"))
                api(project(":modules:file-picker-api"))
                // A background source draws itself, so the contract names Compose.
                api(libs.compose.runtime)
                api(libs.compose.ui)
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
    // to BackgroundApi.VERSION.
    systemProperty("nexira.backgroundApi", providers.gradleProperty("nexira.backgroundApi").get())
}

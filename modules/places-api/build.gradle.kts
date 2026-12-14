import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.abi.ExperimentalAbiValidation

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.android.kmp.library)
}

// What a module compiles against to bring a place a navigation leads to, a section like packs or settings, and what a
// navigation reads to show the places and open one. Over a scene rather than as pages: one place open at a time, no
// history. No launcher type and no Compose beyond the widget kernel's.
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
        namespace = "dev.hivens.places.api"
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
                // What this contract actually names, rather than the widget kernel it used to take them
                // through. A place is a section a navigation leads to, and nothing of it is a widget except
                // the kind that draws one, so a new interface does not inherit the kernel to declare a place.
                api(project(":kernel:scope"))
                api(project(":kernel:widget-model"))
            }
        }

        getByName("jvmSharedMain") {
            dependencies {
                api(project(":kernel:module-api"))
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
    // to PlacesApi.VERSION.
    systemProperty("nexira.placesApi", providers.gradleProperty("nexira.placesApi").get())
}

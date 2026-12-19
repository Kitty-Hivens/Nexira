import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    // The tests keep a value of their own in a domain.
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.android.kmp.library)
}

// Where the settings domains of the modules are kept: one file per domain, in a folder of the application's data.
//
// A module declares a domain and the application answers `SettingsStores`, and every application answers it the same
// way, so the answer is an artifact each of them takes rather than a copy in each. It knows no module and no setting:
// a domain brings its own type, defaults and serializer.
kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin skips them; set it here so
    // org.gradle.jvm.version matches the JDK 25 modules.
    jvmToolchain(25)
    jvm()
    android {
        namespace = "dev.hivens.settings.files"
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
                // api, not implementation: a store of a domain is what this hands out.
                api(project(":kernel:services"))
                api(libs.kotlinx.serialization.json)
                implementation(project(":artifacts:files"))
                implementation(project(":artifacts:read-only-stores"))
                implementation(libs.kotlinx.coroutines.core)
                implementation(libs.slf4j.api)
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
}

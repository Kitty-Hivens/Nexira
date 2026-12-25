import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
}

// What an installed pack's folder holds and how the launcher keeps track of it: the two names of a file that can be
// switched off, the record of what the pack placed, the changes a held file still owes, and the scan an update compares
// with. Nothing in it is any source's: which files a build ships is the caller's to say.
kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin skips them. Set here, org.gradle.jvm.version
    // matches the JDK 25 modules.
    jvmToolchain(25)

    jvm()
    android {
        namespace = "dev.hivens.pack.content"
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
                // The manifest an instance's state is scanned into.
                api(project(":artifacts:file-manifest"))
                implementation(project(":artifacts:files"))
                implementation(project(":artifacts:transfers"))
                implementation(libs.kotlinx.coroutines.core)
                // The game writes the list of its resource packs as JSON.
                implementation(libs.kotlinx.serialization.json)
                implementation(libs.slf4j.api)
            }
        }

        getByName("jvmTest") {
            dependencies {
                implementation(kotlin("test"))
                implementation(libs.kotlinx.coroutines.test)
                implementation(libs.slf4j.simple)
            }
        }
    }
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

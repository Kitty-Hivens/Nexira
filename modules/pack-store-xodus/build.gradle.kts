import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.android.kmp.library)
}

// A store of the records of installed packs in a Xodus database, answering the packs API's PackRepository. One
// provider of it and not the only possible one: an assembly that keeps its records another way brings another, and
// moves the records over itself. Found through META-INF/services, the way every provider of a contract is.
//
// Both platforms, since Xodus is plain JVM and a phone keeps its packs the same way.
kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin skips them. Set here, org.gradle.jvm.version
    // matches the JDK 25 modules.
    jvmToolchain(25)

    jvm()
    android {
        namespace = "dev.hivens.pack.store.xodus"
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
                api(project(":modules:packs-api"))
                // Where the application keeps its files, which the store's own folder is in.
                implementation(project(":modules:app-files-api"))
                implementation(project(":artifacts:xodus"))
                implementation(project(":artifacts:files"))
                // The record of a store a newer build wrote, which this build reads and does not write over.
                implementation(project(":artifacts:read-only-stores"))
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

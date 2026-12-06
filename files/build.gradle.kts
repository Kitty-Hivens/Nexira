import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
}

// Files on disk, done so that neither a power loss nor a hostile document can hurt what is on them.
//
// A write lands whole or not at all, with the bytes and the rename both flushed. A credential file is
// owner-only from the moment it is created rather than tightened afterwards. A path out of a document is
// refused when it resolves outside the directory it was meant for. An archive is unpacked under a budget.
// A move on Windows is retried while something else briefly holds the file. UTF-8 is read and written
// strictly, which the JDK offers and Android's own `Files` does not.
//
// It owns no subject in the launcher: the packs, the accounts and the update all write files, and none of
// them owns writing. So it is an artifact they depend on rather than anybody's API, which is the shape the
// rule already sanctions for a thing two parts need and neither owns. It came out of `client-core`, where
// it was two fifths of the lines and where every part that wanted a safe write had to depend on the engine
// to get one.
//
// Depends on nothing of the launcher, which is what makes it extractable at all.
kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin skips them; set it here so
    // org.gradle.jvm.version matches the JDK 27 modules.
    jvmToolchain(27)
    jvm()
    android {
        namespace = "dev.hivens.files"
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
                // A write that could not be flushed, a mode that could not be set and a retry that gave up
                // are all logged rather than thrown, since the caller needed the file written either way.
                implementation(libs.slf4j.api)
                // A zip opened so the file can still be replaced while it is read.
                implementation(libs.commons.compress)
                // The lock over a directory is a coroutine mutex: its holders suspend across IO.
                implementation(libs.kotlinx.coroutines.core)
            }
        }

        getByName("jvmTest") {
            dependencies {
                implementation(kotlin("test"))
                implementation(libs.kotlinx.coroutines.test)
            }
        }
    }
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

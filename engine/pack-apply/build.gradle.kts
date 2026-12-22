import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.android.kmp.library)
}

// What every change to an installed pack runs inside: a snapshot to return to, a journal marker that outlives a crash,
// and the one way back to a snapshot, the files into the instance and the build onto its record. Whoever rewrites an
// instance (an update, a switch, a reattach) runs it through ApplyGuard, and whoever undoes one goes through
// PackRollback. Nothing in it is any source's: which files a build placed is the caller's to say.
kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin skips them. Set here, org.gradle.jvm.version
    // matches the JDK 25 modules.
    jvmToolchain(25)

    jvm()
    android {
        namespace = "dev.hivens.pack.apply"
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
                // The record a snapshot holds and a rollback writes, and the store it is written to.
                api(project(":modules:packs-api"))
                // The files an instance keeps about itself, and which paths a manual rollback may remove.
                implementation(project(":engine:pack-content"))
                implementation(project(":artifacts:files"))
                implementation(libs.kotlinx.serialization.json)
                implementation(libs.kotlinx.coroutines.core)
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

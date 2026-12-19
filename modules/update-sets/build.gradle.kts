import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.android.kmp.library)
}

// The launcher as a set on disk: what one release is made of on one platform (its signed index and the layers it
// names), the sets kept under the data directory and the pointer to the one that runs, how two versions order, the
// keys an index is trusted from, and the decision the installed launcher makes at every start, to hand the start to
// the newest set or to run itself.
//
// The update module fetches and makes sets over this, and the bootstrapper reads them with it. Neither reaches the
// other through it, so it is a library both depend on rather than an API: it has no id and no door. It names no
// network and nothing of the launcher, which is what lets the bootstrapper be built from it alone.
kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin skips them. Set here, so
    // org.gradle.jvm.version matches the JDK 25 modules.
    jvmToolchain(25)
    jvm()
    android {
        namespace = "dev.hivens.update.sets"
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
                implementation(project(":artifacts:files"))
                implementation(libs.kotlinx.serialization.json)
                implementation(libs.slf4j.api)
            }
        }

        getByName("jvmTest") {
            dependencies {
                implementation(kotlin("test"))
                implementation(libs.kotlinx.coroutines.core)
                implementation(libs.slf4j.simple)
            }
        }
    }
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    // ReleaseSetScriptTest runs the release build's script against the reader of what it writes.
    val releaseScript = rootProject.layout.projectDirectory.file("scripts/make-release-set.py")
    inputs.file(releaseScript).withPropertyName("releaseSetScript").withPathSensitivity(PathSensitivity.NONE)
    systemProperty("nexira.test.releaseSetScript", releaseScript.asFile.absolutePath)
}

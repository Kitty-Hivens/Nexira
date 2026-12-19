import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("nexira.module")
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.kotlin.serialization)
}

// The answer to the application notices contract that reads what the assembly's build wrote among its resources: the
// libraries and what the modules carry, the standard texts of the licenses they are under, and the application's own
// license, the repository's LICENSE copied in by this build. Both platforms, as every assembly ships licenses.
kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin skips
    // them. Set here, org.gradle.jvm.version matches the JDK 25 modules.
    jvmToolchain(25)

    jvm()
    android {
        namespace = "dev.hivens.app.notices"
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
                api(project(":modules:app-notices-api"))
                implementation(libs.kotlinx.serialization.json)
                implementation(libs.kotlinx.coroutines.core)
                // What a module declares about itself.
                implementation(project(":kernel:module-api"))
            }
        }

        getByName("jvmTest") {
            dependencies {
                implementation(kotlin("test"))
            }
        }
    }
}

// The application's own license as the repository holds it, so what is shown is the one text there is rather than a copy
// kept here that could drift from it.
val copyLicense = tasks.register<Copy>("copyLicense") {
    from(rootProject.file("LICENSE")) { rename { "LICENSE.txt" } }
    into(layout.buildDirectory.dir("generated/license/dev/hivens/app/notices"))
}
kotlin.sourceSets.named("jvmSharedMain") { resources.srcDir(files(layout.buildDirectory.dir("generated/license")).builtBy(copyLicense)) }

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    systemProperty("nexira.appNoticesApi", providers.gradleProperty("nexira.appNoticesApi").get())
}

// What this module says about itself, written into its artifact so a loader that never saw this project can read what
// it answers to. See nexira.module.
module {
    id = "nexira.app.notices.nexira"
    provides("nexira.app.notices" to "1.0")
}

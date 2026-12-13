import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("nexira.module")
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.buildconfig)
}

// Nexira's own answer to the application information contract: its name, how the desktop and the systems under it
// know it, and the version the build stamped. The one place the launcher's identity is written, which is the reason it
// is a module and not a constant in the engine: a fork that renames itself replaces this and touches nothing else.
//
// Both platforms, because what reads the identity is mostly code shared with Android, and a provider on one of them
// would leave a title and a version unanswered on the other.
kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin skips
    // them. Set here, org.gradle.jvm.version matches the JDK 27 modules.
    jvmToolchain(27)

    jvm()
    android {
        namespace = "dev.hivens.app.information"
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
                api(project(":modules:app-information-api"))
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

// The version as the distribution build stamps it: the root sets every project's version from the same property, so
// this is the one value a release carries and not a copy kept beside it.
buildConfig {
    packageName("dev.hivens.app.information")
    useKotlinOutput { internalVisibility = true }
    buildConfigField("String", "VERSION", "\"${project.version}\"")
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    systemProperty("nexira.appInformationApi", providers.gradleProperty("nexira.appInformationApi").get())
    // What the test holds the provider's window class to: the desktop entry the packaging installs.
    systemProperty("nexira.desktopEntry", rootProject.file("resources/nexira.desktop").absolutePath)
}

// What this module says about itself, written into its artifact so a loader that never saw this project can read what
// it answers to. See nexira.module.
module {
    id = "nexira.app.information.nexira"
    provides("nexira.app.information" to "1.0")
}

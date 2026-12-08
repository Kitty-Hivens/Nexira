import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
}

// The game's console as a module: the window of lines the games and the launcher print, the session files beside
// them, what is typed into it and the commands it answers. It reads the launches from the engine's controller, so it
// writes every line whatever the interface draws, and answers the console API's console. A document that does not
// name it has no console. Whether the console is on screen and how it draws stay the host's.
kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin skips
    // them. Set here, org.gradle.jvm.version matches the JDK 27 modules.
    jvmToolchain(27)

    jvm()
    android {
        namespace = "dev.hivens.console"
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
                api(project(":console-api"))
                api(project(":module-api"))
                api(project(":module-model"))
                api(project(":scope"))
                api(project(":services"))
                // The words the console prints a launch in, the language module's where it is brought in.
                implementation(project(":i18n-api"))
                implementation(project(":redaction"))
                implementation(project(":launch"))
                implementation(project(":client-core"))
                implementation(project(":client-launcher"))
                implementation(libs.slf4j.api)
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

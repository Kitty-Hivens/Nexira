import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
}

// The game's console as a module: the window of lines the games and the launcher print, the session files beside
// them, what is typed into it and the commands it answers. It reads the launches from the engine's controller, so it
// writes every line whatever the interface draws, and answers the console API's console. A document that does not
// name it has no console. Whether the console is on screen stays the host's.
kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin skips
    // them. Set here, org.gradle.jvm.version matches the JDK 25 modules.
    jvmToolchain(25)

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
                api(project(":modules:console-api"))
                api(project(":kernel:module-api"))
                api(project(":kernel:module-model"))
                api(project(":kernel:scope"))
                api(project(":kernel:services"))
                // The words the console prints a launch in, the language module's where it is brought in.
                implementation(project(":modules:i18n-api"))
                implementation(project(":artifacts:redaction"))
                implementation(project(":engine:launch"))
                implementation(project(":engine:client-core"))
                // What `mem` prints, and since when the process runs where its runtime does not say.
                implementation(project(":artifacts:process-memory"))
                implementation(project(":artifacts:action-ring"))
                implementation(project(":engine:client-launcher"))
                // How the console draws, kept in a file.
                implementation(libs.kotlinx.serialization.json)
                implementation(libs.slf4j.api)
            }
        }

        getByName("jvmTest") {
            dependencies {
                runtimeOnly(project(":artifacts:process-memory-hotspot"))
                implementation(kotlin("test"))
                implementation(libs.kotlinx.coroutines.test)
            }
        }
    }
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

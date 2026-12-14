import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.compose)
    alias(libs.plugins.kotlin.compose.compiler)
    alias(libs.plugins.android.kmp.library)
}

// The launcher's own recovery: a small desktop of windows under the mark, drawn in the window in place of the
// shell where the boot failed, where the person asked for recovery, or where the interface was given up on. It
// knows the recovery API, the kit and its own words, and nothing of the launcher: what may be switched off and
// what may be reset arrive as data, already named by whoever owns them. Compiled into the application, as a
// surface for a launcher whose modules failed has to be.
kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin skips
    // them. Set here, org.gradle.jvm.version matches the JDK 25 modules.
    jvmToolchain(25)

    jvm()
    android {
        namespace = "dev.hivens.recovery"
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
                api(project(":modules:recovery-api"))
                api(project(":kernel:module-api"))
                api(project(":kernel:module-model"))
                api(project(":kernel:scope"))
                implementation(project(":modules:i18n-api"))
                implementation(project(":ui:nx-ui"))
                // Named because this module declares them: the kit it draws with reads the look's manager and its
                // icons, so they are what its own classes carry, and a declaration is read off the classes.
                implementation(project(":look:manager-api"))
                // Opening the folder the logs are in, where the assembly brought something that opens addresses.
                implementation(project(":host:opener-api"))
                implementation(libs.compose.runtime)
                implementation(libs.compose.foundation)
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

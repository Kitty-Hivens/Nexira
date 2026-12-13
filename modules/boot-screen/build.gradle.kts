import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.compose)
    alias(libs.plugins.kotlin.compose.compiler)
    alias(libs.plugins.android.kmp.library)
}

// The launcher's own boot screen: its mark and name, one thin line in the lead colour that fills as the
// boot goes, the step under way, and an update the start waits for. Brought in by a document that names it
// and answered before the boot, so a document that leaves it out boots behind the bare page. It knows the
// boot API, the kit and the look, and nothing of the launcher. Compiled into the application, as a boot
// screen has to be.
kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin skips
    // them. Set here, org.gradle.jvm.version matches the JDK 27 modules.
    jvmToolchain(27)

    jvm()
    android {
        namespace = "dev.hivens.boot.screen"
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
                api(project(":modules:boot-api"))
                api(project(":kernel:module-api"))
                api(project(":kernel:module-model"))
                api(project(":kernel:scope"))
                implementation(project(":modules:i18n-api"))
                implementation(project(":ui:nx-ui"))
                implementation(project(":look:manager-api"))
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

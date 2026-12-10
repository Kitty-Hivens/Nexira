import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.compose)
    alias(libs.plugins.kotlin.compose.compiler)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.ksp)
}

// The launcher's settings: the page with its categories, the appearance, console, network, SmartyCraft, advanced and
// diagnostics sections, and the screen widget screen.settings the pages draw it with. It answers the settings page's
// API and contributes the screen. It knows the engine (the launcher's settings, where its files are, the certificates
// let through, the diagnostic bundle, all offered by the host or the engine's own), its configuration and the kernel,
// never the host.
kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin skips
    // them. Set here, org.gradle.jvm.version matches the JDK 27 modules.
    jvmToolchain(27)

    jvm()
    android {
        namespace = "dev.hivens.settings.page"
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

        getByName("commonMain") {
            dependencies {
                implementation(libs.compose.runtime)
            }
        }

        getByName("jvmSharedMain") {
            dependencies {
                api(project(":settings-page-api"))
                // Who this application is, as its contract: the name and version this shows.
                implementation(project(":app-information-api"))
                api(project(":widget-api"))
                implementation(project(":pages-api"))
                implementation(project(":about-page-api"))
                implementation(project(":background-page-api"))
                implementation(project(":console-api"))
                // The console's Braille face, which the console section previews its art in.
                implementation(project(":console-page"))
                implementation(project(":system-api"))
                implementation(project(":i18n-api"))
                implementation(project(":client-config"))
                implementation(project(":client-core"))
                implementation(project(":client-launcher"))
                implementation(project(":nx-ui"))
                implementation(project(":ui-puppet"))
                implementation(libs.compose.foundation)
                // The kit's buttons still name Material's types in their parameters.
                implementation(libs.compose.material3)
                implementation(libs.slf4j.api)
            }
        }

        getByName("jvmTest") {
            dependencies {
                implementation(kotlin("test"))
                // Who this application is: what the code under test reads, answered the way an assembly answers it.
                runtimeOnly(project(":app-information"))
            }
        }
    }
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

// The host's registry, one per target, under a name of this module's own: two modules emitting
// the processor's default object would collide on the classpath and one would lose its widgets.
dependencies {
    add("kspJvm", project(":widget-processor"))
    add("kspAndroid", project(":widget-processor"))
}

ksp {
    arg("widgetRegistryPackage", "dev.hivens.settings.page.generated")
    arg("widgetRegistryName", "SettingsPageWidgetRegistry")
}

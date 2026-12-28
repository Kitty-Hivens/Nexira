import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.compose)
    alias(libs.plugins.kotlin.compose.compiler)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.ksp)
}

// The launcher's settings: the page with its categories, the appearance, console, advanced and
// diagnostics sections, the sections other modules bring, and the screen widget screen.settings the pages draw it with. It answers the settings page's
// API and contributes the screen. It knows the engine (the launcher's settings, where its files are, the diagnostic
// bundle, all offered by the host or the engine's own), its configuration and the kernel, never the host.
kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin skips
    // them. Set here, org.gradle.jvm.version matches the JDK 25 modules.
    jvmToolchain(25)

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
                api(project(":pages:settings-page-api"))
                // Who this application is, as its contract: the name and version this shows.
                implementation(project(":modules:app-information-api"))
                api(project(":kernel:widget-api"))
                implementation(project(":modules:file-picker-api"))
                implementation(project(":pages:pages-api"))
                implementation(project(":pages:about-page-api"))
                implementation(project(":pages:background-page-api"))
                implementation(project(":pages:pack-page-api"))
                implementation(project(":modules:sound-api"))
                implementation(project(":look:sound-api"))
                implementation(project(":modules:console-api"))
                // The console's Braille face, which the console section previews its art in.
                implementation(project(":pages:console-page"))
                implementation(project(":modules:system-api"))
                implementation(project(":modules:i18n-api"))
                implementation(project(":modules:update-api"))
                implementation(project(":modules:diagnostics-api"))
                implementation(project(":artifacts:action-ring"))
                implementation(project(":modules:news-api"))
                implementation(project(":modules:packs-api"))
                // The selector of memory a pack's page has as well, and a size in words.
                implementation(project(":pages:pack-ui-kit"))
                implementation(project(":artifacts:machine"))
                implementation(project(":artifacts:jvm-args"))
                // Whether a game is up, which the data is not moved from under, and what a game is launched with.
                implementation(project(":engine:launch-api"))
                implementation(project(":engine:client-core"))
                implementation(project(":engine:client-launcher"))
                implementation(project(":ui:nx-ui"))
                implementation(libs.compose.foundation)
                // The kit's buttons still name Material's types in their parameters.
                implementation(libs.compose.material3)
                implementation(libs.slf4j.api)
            }
        }

        getByName("jvmTest") {
            dependencies {
                implementation(kotlin("test"))
                // A scene drawn in one theme, on the event thread, in the page's own words.
                implementation(project(":ui:nx-ui-testing"))
                implementation(project(":look:colour-nx"))
                implementation(project(":modules:i18n"))
                implementation(compose.desktop.currentOs)
                // Who this application is: what the code under test reads, answered the way an assembly answers it.
                runtimeOnly(project(":modules:app-information"))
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
    add("kspJvm", project(":kernel:widget-processor"))
    add("kspAndroid", project(":kernel:widget-processor"))
}

ksp {
    arg("widgetRegistryPackage", "dev.hivens.settings.page.generated")
    arg("widgetRegistryName", "SettingsPageWidgetRegistry")
}

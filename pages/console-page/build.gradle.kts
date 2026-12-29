import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.compose)
    alias(libs.plugins.kotlin.compose.compiler)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.ksp)
}

// The console as a page: the log the console module keeps, drawn line by line with its search, filters, highlights and
// command line, as the console's own window shows it and as a pack's page shows its game's output. Over the console
// API, drawn with the kit.
kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin skips
    // them. Set here, org.gradle.jvm.version matches the JDK 25 modules.
    jvmToolchain(25)

    jvm()
    android {
        namespace = "dev.hivens.console.page"
        compileSdk { launcherApi(providers) }
        minSdk = 31
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_25)
        }
        // Compose resources travel as assets of the Android library, which are only packaged when the
        // library takes part in resource processing.
        androidResources {
            enable = true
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
                implementation(libs.compose.components.resources)
            }
        }

        getByName("jvmSharedMain") {
            dependencies {
                api(project(":modules:console-api"))
                api(project(":kernel:widget-api"))
                implementation(project(":modules:i18n-api"))
                implementation(project(":modules:system-api"))
                implementation(project(":ui:nx-ui"))
                implementation(project(":ui:ui-layers"))
                implementation(libs.compose.foundation)
                // The kit's buttons still name Material's types in their parameters.
                implementation(libs.compose.material3)
                // Saving the log goes through the platform's own save dialog.
                implementation(libs.filekit.core)
                implementation(libs.filekit.dialogs.compose)
            }
        }

        getByName("jvmTest") {
            dependencies {
                implementation(project.dependencies.testFixtures(project(":host:toolkit-compose")))
                implementation(kotlin("test"))
                // The log drawn off screen to a picture, which needs Skia for this machine.
                implementation(compose.desktop.currentOs)
            }
        }
    }
}

compose.resources {
    packageOfResClass = "dev.hivens.console.page.generated.resources"
    generateResClass = always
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
    arg("widgetRegistryPackage", "dev.hivens.console.page.generated")
    arg("widgetRegistryName", "ConsolePageWidgetRegistry")
}

import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.compose)
    alias(libs.plugins.kotlin.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.ksp)
}

// The editor module: the resident that arranges the composition it is drawn in, its palette, its panels, its
// history and the presets. It changes the interface through the kernel's document and the widgets' state, and shows
// the module list through the kernel's, all of which the host hands only to a module that declares it depends on
// them, as it would a jar. It knows the kernel, the kit and the pages' API, and nothing of the launcher, so a build
// that leaves it out has no editor, and one that names another has that one.
// Compiled into the application for now and handed to the host as a CompiledModule.
kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin skips
    // them. Set here, org.gradle.jvm.version matches the JDK 25 modules.
    jvmToolchain(25)

    jvm()
    android {
        namespace = "dev.hivens.editor"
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
                api(project(":kernel:widget-api"))
                implementation(project(":pages:pages-api"))
                implementation(project(":modules:i18n-api"))
                implementation(project(":modules:window-input-api"))
                implementation(project(":modules:rails-api"))
                implementation(project(":modules:system-api"))
                implementation(project(":ui:nx-ui"))
                // The look's API the kit's components read, which the module declares it uses.
                implementation(project(":look:manager-api"))
                implementation(project(":ui:ui-layers"))
                implementation(libs.compose.runtime)
                implementation(libs.compose.foundation)
                // The kit's buttons still name Material's colours and elevation in their parameters.
                implementation(libs.compose.material3)
                implementation(libs.kotlinx.serialization.json)
                implementation(libs.slf4j.api)
            }
        }

        getByName("jvmMain") {
            dependencies {
                // No pointer at all while a dragged ghost stands in for one, which is a question the host's cursor
                // contract answers. The phone has no such question and its own file answers it with the default.
                implementation(project(":host:cursor-compose"))
            }
        }

        getByName("jvmTest") {
            dependencies {
                // A scene drawn in one theme, on the event thread, typed into.
                implementation(project(":ui:nx-ui-testing"))
                // A theme to draw the scenes in, and the temporary folders' clean-up.
                implementation(project(":look:colour-nx"))
                implementation(project(":engine:client-core-testing"))
                implementation(compose.desktop.currentOs)
                implementation(kotlin("test"))
                implementation(libs.kotlinx.coroutines.test)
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
    arg("widgetRegistryPackage", "dev.hivens.editor.generated")
    arg("widgetRegistryName", "EditorWidgetRegistry")
}

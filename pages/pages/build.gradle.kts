import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.compose.compiler)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.ksp)
}

// The pages module: the screens the modules bring, which screen a composition starts on,
// the page shown, and the pages host, the widget that draws it with a transition between
// pages. Where back leads is the history module's, which requires this one and works on
// top of it. A document that brings in neither draws no pages at all.
// Compiled into the application for now and handed to the host as a CompiledModule.
kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin skips
    // them. Set here, org.gradle.jvm.version matches the JDK 25 modules.
    jvmToolchain(25)

    jvm()
    android {
        namespace = "dev.hivens.pages"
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
                api(project(":pages:pages-api"))
                api(project(":kernel:widget-api"))
                implementation(project(":ui:nx-ui"))
                // Closing a screen shown over the page goes back, where something keeps a history, and its title is in
                // the words of the module that brought it.
                implementation(project(":pages:history-api"))
                implementation(project(":modules:i18n-api"))
                implementation(libs.compose.runtime)
                implementation(libs.compose.foundation)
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

// The host's registry, one per target, under a name of this module's own: two modules emitting
// the processor's default object would collide on the classpath and one would lose its widgets.
dependencies {
    add("kspJvm", project(":kernel:widget-processor"))
    add("kspAndroid", project(":kernel:widget-processor"))
}

ksp {
    arg("widgetRegistryPackage", "dev.hivens.pages.generated")
    arg("widgetRegistryName", "PagesWidgetRegistry")
}

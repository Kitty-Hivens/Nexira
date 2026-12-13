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

// The wardrobe of skins: the page that previews, imports and applies skins and capes, the screen widget
// screen.wardrobe the pages draw it with, and the skins themselves, the player skins with their cache, the library on
// disk, the default skins and the clan standing a cape needs, kept as services of this module that the profile page
// shows the skin through. It answers the wardrobe page's API and contributes the screen. It knows the engine (the
// SmartyCraft channel and where the launcher keeps its files, both offered by the host) and the kernel, never the host.
kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin skips
    // them. Set here, org.gradle.jvm.version matches the JDK 27 modules.
    jvmToolchain(27)

    jvm()
    android {
        namespace = "dev.hivens.wardrobe.page"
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
                implementation(project(":artifacts:http"))
                implementation(project(":artifacts:files"))
                implementation(project(":artifacts:clock"))
                api(project(":pages:wardrobe-page-api"))
                api(project(":kernel:widget-api"))
                // How an account looks and what puts a skin on it, answered by whoever holds it.
                implementation(project(":engine:client-auth"))
                implementation(project(":engine:client-launcher"))
                implementation(project(":modules:accounts-api"))
                implementation(project(":pages:pages-api"))
                implementation(project(":pages:history-api"))
                implementation(project(":modules:i18n-api"))
                implementation(project(":ui:nx-ui"))
                implementation(project(":ui:ui-layers"))
                implementation(project(":ui:ui-puppet"))
                // The 3D skin view, which the profile page draws through this module too.
                api(project(":engine:client-render3d"))
                implementation(libs.compose.foundation)
                // The kit's buttons still name Material's types in their parameters.
                implementation(libs.compose.material3)
                implementation(libs.ktor.client.core)
                implementation(libs.kotlinx.serialization.json)
                implementation(libs.slf4j.api)
            }
        }

        getByName("jvmTest") {
            dependencies {
                implementation(kotlin("test"))
                // The skins decoded and encoded through Skia, which needs this machine's.
                implementation(compose.desktop.currentOs)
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
    arg("widgetRegistryPackage", "dev.hivens.wardrobe.page.generated")
    arg("widgetRegistryName", "WardrobePageWidgetRegistry")
}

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

// The page of the wardrobe in the nx look: the figure, the shelves and the buttons, with the widget screen.wardrobe the
// pages draw it with. The skins themselves are :modules:wardrobe's, reached through the keys of its API alone. The
// profile page shows a player's skin with the view this module has.
kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin skips
    // them. Set here, org.gradle.jvm.version matches the JDK 25 modules.
    jvmToolchain(25)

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
                api(project(":pages:wardrobe-page-api"))
                api(project(":kernel:widget-api"))
                implementation(project(":modules:file-picker-api"))
                implementation(project(":modules:wardrobe-api"))
                implementation(project(":modules:accounts-api"))
                implementation(project(":pages:pages-api"))
                implementation(project(":pages:history-api"))
                implementation(project(":modules:i18n-api"))
                implementation(project(":ui:nx-ui"))
                implementation(project(":ui:ui-layers"))
                // The 3D skin view, which the profile page draws through this module too.
                api(project(":engine:client-render3d"))
                implementation(libs.compose.foundation)
                // The kit's buttons still name Material's types in their parameters.
                implementation(libs.compose.material3)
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

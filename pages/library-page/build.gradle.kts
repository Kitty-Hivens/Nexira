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

// The library of the player's packs as a page: its screen, the header over the list and the list of packs that fill its
// slots, and the way a pack is made from scratch or imported from an archive. It answers the library's page API, over
// the pages, the packs and the engine the host offers, drawn with the kit and the pack kit.
kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin skips
    // them. Set here, org.gradle.jvm.version matches the JDK 25 modules.
    jvmToolchain(25)

    jvm()
    android {
        namespace = "dev.hivens.library.page"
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
                api(project(":pages:library-page-api"))
                api(project(":kernel:widget-api"))
                implementation(project(":pages:pack-ui-kit"))
                implementation(project(":pages:pages-api"))
                implementation(project(":modules:packs-api"))
                implementation(project(":pages:pack-page-api"))
                implementation(project(":pages:pack-versions-page-api"))
                implementation(project(":pages:browse-page-api"))
                implementation(project(":modules:i18n-api"))
                // Not named here, and unavoidable: what the install and the import services of the launcher
                // hand back is an instance of the engine's own, so the type arrives by inference.
                implementation(project(":engine:client-core"))
                implementation(project(":engine:launch"))
                implementation(project(":engine:client-launcher"))
                implementation(project(":ui:nx-ui"))
                implementation(project(":ui:ui-layers"))
                implementation(project(":ui:ui-puppet"))
                implementation(libs.compose.foundation)
                // The kit's buttons still name Material's types in their parameters.
                implementation(libs.compose.material3)
                implementation(libs.kotlinx.serialization.json)
                // A pack's banner and icon, drawn by the image loader the host sets up.
                implementation("io.coil-kt.coil3:coil-compose:${libs.versions.coil.get()}") { exclude(group = "org.jetbrains.skiko") }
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

// The host's registry, one per target, under a name of this module's own: two modules emitting
// the processor's default object would collide on the classpath and one would lose its widgets.
dependencies {
    add("kspJvm", project(":kernel:widget-processor"))
    add("kspAndroid", project(":kernel:widget-processor"))
}

ksp {
    arg("widgetRegistryPackage", "dev.hivens.library.page.generated")
    arg("widgetRegistryName", "LibraryPageWidgetRegistry")
}

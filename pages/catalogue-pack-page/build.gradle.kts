import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.compose)
    alias(libs.plugins.kotlin.compose.compiler)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.ksp)
}

// A catalogue source's pack as a page, installed or not: its header with the install, its tabs, and the description,
// builds, changelog and gallery they lead to. It answers the page's API, over the pages, the catalogue and the packs,
// drawn with the kit, the kits the catalogue's pages share and the rich text renderer. The player a video opens in is
// the window's, which whoever draws the page hands it.
kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin skips
    // them. Set here, org.gradle.jvm.version matches the JDK 25 modules.
    jvmToolchain(25)

    jvm()
    android {
        namespace = "dev.hivens.catalogue.pack.page"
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
                api(project(":pages:catalogue-pack-page-api"))
                api(project(":kernel:widget-api"))
                implementation(project(":modules:catalogue-api"))
                implementation(project(":modules:packs-api"))
                implementation(project(":pages:pages-api"))
                // The way back, the installed pack's page an install goes on to, and the window's video.
                implementation(project(":pages:history-api"))
                implementation(project(":pages:pack-page-api"))
                implementation(project(":modules:media-api"))
                implementation(project(":pages:pack-ui-kit"))
                implementation(project(":pages:content-kit"))
                implementation(project(":pages:catalogue-kit"))
                implementation(project(":ui:markup-compose"))
                implementation(project(":modules:i18n-api"))
                implementation(project(":modules:system-api"))
                implementation(project(":ui:nx-ui"))
                implementation(libs.compose.foundation)
                // The kit's buttons still name Material's types in their parameters.
                implementation(libs.compose.material3)
            }
        }

        getByName("jvmTest") {
            dependencies {
                implementation(kotlin("test"))
                // The page's body drawn off screen in one theme.
                implementation(project(":ui:nx-ui-testing"))
                implementation(project(":look:colour-nx"))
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
    arg("widgetRegistryPackage", "dev.hivens.catalogue.pack.page.generated")
    arg("widgetRegistryName", "CataloguePackPageWidgetRegistry")
}

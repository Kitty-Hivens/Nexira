import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.compose)
    alias(libs.plugins.kotlin.compose.compiler)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.ksp)
}

// The catalogue's browse as a page: its screen with the search box and the results in its slots, the cards of packs
// and projects it lists, and the right rail's choice of what is searched with a block for each filter. It answers the
// browse's page API, over the pages and the catalogue, drawn with the kit, the pack kit, the content kit and the
// catalogue kit.
kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin skips
    // them. Set here, org.gradle.jvm.version matches the JDK 25 modules.
    jvmToolchain(25)

    jvm()
    android {
        namespace = "dev.hivens.browse.page"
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
                api(project(":pages:browse-page-api"))
                api(project(":kernel:widget-api"))
                implementation(project(":modules:catalogue-api"))
                implementation(project(":pages:pack-ui-kit"))
                implementation(project(":pages:content-kit"))
                implementation(project(":pages:catalogue-kit"))
                implementation(project(":pages:pages-api"))
                // The way back to the pack that is installed into.
                implementation(project(":pages:history-api"))
                implementation(project(":pages:pack-page-api"))
                implementation(project(":pages:catalogue-pack-page-api"))
                implementation(project(":pages:project-page-api"))
                implementation(project(":modules:i18n-api"))
                implementation(project(":ui:nx-ui"))
                implementation(project(":artifacts:pictures"))
                implementation(project(":ui:ui-layers"))
                implementation(libs.compose.foundation)
                // The kit's buttons still name Material's types in their parameters.
                implementation(libs.compose.material3)
                // The cards' banners and icons, drawn and loaded ahead by the image loader the host sets up.
                implementation("io.coil-kt.coil3:coil-compose:${libs.versions.coil.get()}") { exclude(group = "org.jetbrains.skiko") }
            }
        }

        getByName("jvmMain") {
            dependencies {
                // A source's own mark, which comes as SVG, decoded where the desktop can.
                implementation(libs.compose.components.resources)
            }
        }

        getByName("jvmTest") {
            dependencies {
                implementation(kotlin("test"))
                // The search box typed into and drawn off screen, in one theme and the page's own words.
                implementation(project(":ui:nx-ui-testing"))
                implementation(project(":look:colour-nx"))
                implementation(project(":modules:i18n"))
                // The launch of a pack, which holds an install into it up.
                implementation(project(":modules:packs-api"))
                // The mirror's filter of who built a pack, and the catalogue's game versions as the fixtures carry them.
                implementation(project(":modules:source-mirror"))
                implementation(project(":modules:source-modrinth"))
                implementation(libs.kotlinx.serialization.json)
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
    arg("widgetRegistryPackage", "dev.hivens.browse.page.generated")
    arg("widgetRegistryName", "BrowsePageWidgetRegistry")
}

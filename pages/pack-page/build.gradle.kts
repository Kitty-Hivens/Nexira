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

// An installed pack's page: its content, files, worlds and logs, the version picker of a mod, the settings sheet with its
// sections, and the stage, the style they are drawn in unless another module's is chosen. It answers the pack page's API, over the pages,
// the packs, the console and the engine the host offers, drawn with the kit and the pack kit.
kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin skips
    // them. Set here, org.gradle.jvm.version matches the JDK 25 modules.
    jvmToolchain(25)

    jvm()
    android {
        namespace = "dev.hivens.pack.page"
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
                implementation(project(":artifacts:transfers"))
                api(project(":pages:pack-page-api"))
                api(project(":modules:activity-api"))
                api(project(":kernel:widget-api"))
                implementation(project(":modules:file-picker-api"))
                implementation(project(":pages:pack-ui-kit"))
                // The banner's video, which the media module plays where one is brought in.
                implementation(project(":modules:media-api"))
                implementation(project(":pages:pages-api"))
                // What the page leads to, and the way back from it.
                implementation(project(":pages:history-api"))
                implementation(project(":pages:pack-versions-page-api"))
                implementation(project(":pages:project-page-api"))
                implementation(project(":pages:browse-page-api"))
                implementation(project(":modules:packs-api"))
                implementation(project(":modules:accounts-api"))
                implementation(project(":modules:catalogue-api"))
                implementation(project(":modules:console-api"))
                // The worlds of the pack, drawn by whatever module brings their widget.
                implementation(project(":modules:worlds-api"))
                // The console view a pack's logs are read in.
                implementation(project(":pages:console-page"))
                implementation(project(":modules:i18n-api"))
                implementation(project(":modules:system-api"))
                implementation(project(":artifacts:machine"))
                implementation(project(":artifacts:jvm-args"))
                implementation(project(":engine:launch"))
                implementation(project(":engine:client-core"))
                implementation(project(":modules:app-files-api"))
                implementation(project(":modules:pack-mods-api"))
                implementation(project(":engine:client-launcher"))
                implementation(project(":engine:pack-content"))
                implementation(project(":engine:pack-scan"))
                implementation(project(":ui:nx-ui"))
                implementation(project(":ui:ui-layers"))
                implementation(libs.compose.foundation)
                // The kit's buttons still name Material's types in their parameters.
                implementation(libs.compose.material3)
                implementation(libs.kotlinx.serialization.json)
                // A pack's banner and icon and a mod's icon, drawn by the image loader the host sets up.
                implementation("io.coil-kt.coil3:coil-compose:${libs.versions.coil.get()}") { exclude(group = "org.jetbrains.skiko") }
                implementation(libs.slf4j.api)
            }
        }

        getByName("jvmTest") {
            dependencies {
                implementation(kotlin("test"))
                implementation(libs.kotlinx.coroutines.test)
                // A scene drawn in one theme, on the event thread, in the page's own words.
                implementation(project(":ui:nx-ui-testing"))
                implementation(project(":look:colour-nx"))
                implementation(project(":modules:i18n"))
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
    arg("widgetRegistryPackage", "dev.hivens.pack.page.generated")
    arg("widgetRegistryName", "PackPageWidgetRegistry")
}

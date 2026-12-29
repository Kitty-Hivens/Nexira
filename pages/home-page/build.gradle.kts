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

// The home page, where the launcher opens: its screen and the widgets the home is made of, the packs to go back to with
// their launch control, the welcome, the time and what moved since the last look. It answers the home page's API, over
// the pages, the packs, the accounts and the launcher's update, drawn with the kit and the pack kit.
kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin skips
    // them. Set here, org.gradle.jvm.version matches the JDK 25 modules.
    jvmToolchain(25)

    jvm()
    android {
        namespace = "dev.hivens.home.page"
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
                api(project(":pages:home-page-api"))
                // Who this application is, as its contract: the name and version this shows.
                implementation(project(":modules:app-information-api"))
                api(project(":kernel:widget-api"))
                implementation(project(":pages:pack-ui-kit"))
                implementation(project(":pages:pages-api"))
                implementation(project(":modules:packs-api"))
                implementation(project(":modules:accounts-api"))
                implementation(project(":modules:update-api"))
                implementation(project(":modules:news-api"))
                implementation(project(":modules:worlds-api"))
                implementation(project(":pages:pack-page-api"))
                implementation(project(":pages:pack-versions-page-api"))
                implementation(project(":pages:browse-page-api"))
                implementation(project(":modules:i18n-api"))
                implementation(project(":modules:system-api"))
                // The launcher's name, which the line about its own update says.
                implementation(project(":engine:launch"))
                implementation(project(":engine:client-core"))
                // The art the kit resolves for a pack.
                implementation(project(":engine:client-launcher"))
                implementation(project(":ui:nx-ui"))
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
                // Who this application is: what the code under test reads, answered the way an assembly answers it.
                runtimeOnly(project(":modules:app-information"))
                // The fit of the lists, measured in one theme.
                implementation(project(":ui:nx-ui-testing"))
                implementation(project(":look:colour-nx"))
                // A band in a page of the kernel's, drawn without a window.
                implementation(project.dependencies.testFixtures(project(":host:toolkit-compose")))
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
    arg("widgetRegistryPackage", "dev.hivens.home.page.generated")
    arg("widgetRegistryName", "HomePageWidgetRegistry")
}

import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.compose)
    alias(libs.plugins.kotlin.compose.compiler)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.ksp)
}

// The builds of an installed pack as a page: what it kept, what changed in each, and the way to switch to one, roll
// back or repair. It answers the builds' page API, over the pages, the packs and the engine the host offers, drawn
// with the kit and the pack kit.
kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin skips
    // them. Set here, org.gradle.jvm.version matches the JDK 25 modules.
    jvmToolchain(25)

    jvm()
    android {
        namespace = "dev.hivens.pack.versions.page"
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
                api(project(":pages:pack-versions-page-api"))
                api(project(":kernel:widget-api"))
                implementation(project(":pages:pack-ui-kit"))
                implementation(project(":pages:pages-api"))
                implementation(project(":pages:history-api"))
                implementation(project(":pages:pack-page-api"))
                implementation(project(":modules:i18n-api"))
                // The release channel a build is labelled with.
                implementation(project(":modules:catalogue-api"))
                implementation(project(":engine:launch"))
                implementation(project(":engine:client-core"))
                implementation(project(":engine:client-launcher"))
                implementation(project(":ui:nx-ui"))
                implementation(libs.compose.foundation)
                // The kit's buttons still name Material's types in their parameters.
                implementation(libs.compose.material3)
                // A mod's icon in the changes between builds, drawn by the image loader the host sets up.
                implementation("io.coil-kt.coil3:coil-compose:${libs.versions.coil.get()}") { exclude(group = "org.jetbrains.skiko") }
            }
        }

        getByName("jvmTest") {
            dependencies {
                implementation(kotlin("test"))
                // A part of the page drawn off screen, in one theme.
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
    arg("widgetRegistryPackage", "dev.hivens.pack.versions.page.generated")
    arg("widgetRegistryName", "PackVersionsPageWidgetRegistry")
}

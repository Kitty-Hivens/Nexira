import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.compose)
    alias(libs.plugins.kotlin.compose.compiler)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.ksp)
}

// The parts the catalogue's pages share, drawn with the kit, the pack kit and the content kit: the header of a
// project's or a pack's page and its facts, the table of builds and the changelog, the install that asks where, the
// search a tag opens, the follower that keeps a catalogue link inside the launcher, and the blocks the right rail
// describes a project with. No screen and no key of its own.
kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin skips
    // them. Set here, org.gradle.jvm.version matches the JDK 25 modules.
    jvmToolchain(25)

    jvm()
    android {
        namespace = "dev.hivens.catalogue.kit"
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
                api(project(":kernel:widget-api"))
                api(project(":modules:catalogue-api"))
                implementation(project(":pages:pack-ui-kit"))
                implementation(project(":pages:content-kit"))
                implementation(project(":pages:pages-api"))
                implementation(project(":modules:packs-api"))
                implementation(project(":modules:accounts-api"))
                implementation(project(":pages:pack-page-api"))
                implementation(project(":pages:browse-page-api"))
                implementation(project(":pages:catalogue-pack-page-api"))
                implementation(project(":pages:project-page-api"))
                implementation(project(":modules:i18n-api"))
                implementation(project(":modules:system-api"))
                // The source a catalogue link is read as.
                implementation(project(":engine:launch-api"))
                implementation(project(":engine:client-launcher"))
                implementation(project(":ui:nx-ui"))
                implementation(project(":ui:ui-layers"))
                implementation(libs.compose.foundation)
                // The kit's buttons still name Material's types in their parameters.
                implementation(libs.compose.material3)
                // A project's mark, a pack's icon and a creator's face, drawn by the image loader the host sets up.
                implementation("io.coil-kt.coil3:coil-compose:${libs.versions.coil.get()}") { exclude(group = "org.jetbrains.skiko") }
            }
        }

        getByName("jvmTest") {
            dependencies {
                implementation(kotlin("test"))
                implementation(libs.kotlinx.coroutines.test)
                // The window's browse a tag's search is asked of, and the library a search leaves behind.
                implementation(project(":modules:catalogue"))
                // The kit's parts drawn off screen, in one theme and the kit's own words.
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
    arg("widgetRegistryPackage", "dev.hivens.catalogue.kit.generated")
    arg("widgetRegistryName", "CatalogueKitWidgetRegistry")
}

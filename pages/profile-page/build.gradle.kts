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

// The player's profile: the page with a section per sign-in provider, the choice of who plays, the skin upload, and the screen
// widget screen.profile the pages draw it with. It answers the profile page's API and contributes the screen. Over the
// accounts API and the sign-in forms of :modules:accounts-nx, and the wardrobe's skins for the player's skin, drawn with
// the kit.
kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin skips
    // them. Set here, org.gradle.jvm.version matches the JDK 25 modules.
    jvmToolchain(25)

    jvm()
    android {
        namespace = "dev.hivens.profile.page"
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
                api(project(":pages:profile-page-api"))
                api(project(":kernel:widget-api"))
                implementation(project(":modules:file-picker-api"))
                implementation(project(":modules:accounts-api"))
                // The sign-in forms of its sections, which the card of accounts opens as well.
                implementation(project(":modules:accounts-nx"))
                implementation(project(":pages:pages-api"))
                implementation(project(":modules:i18n-api"))
                implementation(project(":modules:system-api"))
                // The skins the profile shows are the wardrobe's, and so is the 3D view they are drawn in.
                implementation(project(":modules:wardrobe-api"))
                implementation(project(":modules:smartycraft-api"))
                implementation(project(":pages:wardrobe-page-api"))
                implementation(project(":pages:wardrobe-page"))
                implementation(project(":engine:client-launcher"))
                implementation(project(":engine:client-render3d"))
                implementation(project(":modules:raster-api"))
                implementation(project(":ui:nx-ui"))
                implementation(libs.compose.foundation)
                // The kit's buttons still name Material's types in their parameters.
                implementation(libs.compose.material3)
                implementation(libs.slf4j.api)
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
    arg("widgetRegistryPackage", "dev.hivens.profile.page.generated")
    arg("widgetRegistryName", "ProfilePageWidgetRegistry")
}

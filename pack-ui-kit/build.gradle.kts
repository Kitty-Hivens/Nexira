import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.compose)
    alias(libs.plugins.kotlin.compose.compiler)
    alias(libs.plugins.android.kmp.library)
}

// The parts the pages of packs share, drawn with the kit: the launch control, the guards a pack's rewrite and delete
// go through, the pictures, badges and chips of packs, the loader picker, and the helpers they format with. No screen
// and no widget of its own. What its parts are made from is the engine's, which the host offers it.
kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin skips
    // them. Set here, org.gradle.jvm.version matches the JDK 27 modules.
    jvmToolchain(27)

    jvm()
    android {
        namespace = "dev.hivens.pack.ui.kit"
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
                implementation(project(":transfers"))
                api(project(":widget-api"))
                implementation(project(":packs-api"))
                implementation(project(":pages-api"))
                implementation(project(":accounts-api"))
                implementation(project(":catalogue-api"))
                implementation(project(":profile-page-api"))
                implementation(project(":pack-versions-page-api"))
                implementation(project(":i18n-api"))
                implementation(project(":launch"))
                implementation(project(":client-core"))
                implementation(project(":client-launcher"))
                implementation(project(":nx-ui"))
                implementation(project(":ui-puppet"))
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

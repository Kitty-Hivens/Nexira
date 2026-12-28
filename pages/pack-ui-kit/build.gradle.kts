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
    // them. Set here, org.gradle.jvm.version matches the JDK 25 modules.
    jvmToolchain(25)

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
                api(project(":kernel:widget-api"))
                implementation(project(":modules:packs-api"))
                implementation(project(":pages:pages-api"))
                implementation(project(":modules:accounts-api"))
                implementation(project(":modules:catalogue-api"))
                implementation(project(":pages:profile-page-api"))
                implementation(project(":pages:pack-versions-page-api"))
                implementation(project(":modules:i18n-api"))
                implementation(project(":modules:system-api"))
                implementation(project(":engine:launch"))
                // How much memory the machine has, which the memory selector offers a share of.
                implementation(project(":artifacts:machine"))
                implementation(project(":engine:client-core"))
                implementation(project(":engine:client-launcher"))
                implementation(project(":ui:nx-ui"))
                implementation(libs.compose.foundation)
                // The kit's buttons still name Material's types in their parameters.
                implementation(libs.compose.material3)
                // The colours of a pack's banner, asked of the image loader the host sets up.
                implementation("io.coil-kt.coil3:coil-compose:${libs.versions.coil.get()}") { exclude(group = "org.jetbrains.skiko") }
                implementation(libs.slf4j.api)
            }
        }

        getByName("jvmTest") {
            dependencies {
                implementation(kotlin("test"))
                implementation(project(":modules:i18n"))
            }
        }
    }
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

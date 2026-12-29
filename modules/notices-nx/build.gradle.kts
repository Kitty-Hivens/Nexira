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

// The notices drawn with the kit: the stack of live notices over the window and the history of what was posted. Over the
// notices API only. Whatever keeps the notices is another module's.
kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin skips
    // them. Set here, org.gradle.jvm.version matches the JDK 25 modules.
    jvmToolchain(25)

    jvm()
    android {
        namespace = "dev.hivens.notices.nx"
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
                api(project(":modules:notices-api"))
                api(project(":kernel:widget-api"))
                implementation(project(":modules:i18n-api"))
                implementation(project(":ui:nx-ui"))
                implementation(project(":look:sound-api"))
                implementation(libs.compose.foundation)
                implementation(libs.slf4j.api)
                // The kit's buttons still name Material's types in their parameters.
                implementation(libs.compose.material3)
                // A sender's picture, drawn by the image loader the host sets up.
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
    arg("widgetRegistryPackage", "dev.hivens.notices.nx.generated")
    arg("widgetRegistryName", "NoticesNxWidgetRegistry")
}

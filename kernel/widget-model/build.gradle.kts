import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.abi.ExperimentalAbiValidation

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.android.kmp.library)
}

// Pure data module. No Compose, no UI dep, no @Composable. Consumers
// that only want the data shape (launcher persistence, future CLI /
// TUI surfaces that never touch Compose) depend on this module;
// Compose-tainted bits live in :widget-api one layer up.
//
// Everything is common code except the two objects that read the bundled
// layout JSON out of the classpath, which sit with their resources in the
// source set both JVM targets share.
kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin
    // skips them; set it here so org.gradle.jvm.version matches the JDK 27 modules.
    jvmToolchain(27)

    // Part of what a module jar is compiled against, so its public surface is
    // checked against the dump in api/ the way :widget-api's is.
    @OptIn(ExperimentalAbiValidation::class)
    abiValidation()

    jvm()
    android {
        namespace = "dev.hivens.widget.model"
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
                // api (not implementation): WidgetInstance.props is a JsonObject and
                // WidgetDescriptor in :widget-api now exposes KSerializer +
                // JsonObject for typed props, so the serialization types must be on
                // the compile classpath of modules that depend on :widget-model.
                api(libs.kotlinx.serialization.json)
                // api (not implementation): WidgetDataSource.state is a StateFlow on the
                // public contract, so downstream modules (widget-api, app) need the
                // coroutines types on their compile classpath. Stays Compose-free.
                api(libs.kotlinx.coroutines.core)
                // api (not implementation): CompiledModule and the module graph answer in ApiVersion, which the
                // module system owns and this kernel only uses, so every consumer of this needs it in hand.
                api(project(":kernel:module-model"))
                // api (not implementation): a source and a command key say which level they live at, and the
                // scope tree belongs to the services system, which answers in the same levels. Only the tree
                // itself is read from here, so this stays Compose-free.
                api(project(":kernel:services"))
            }
        }

        getByName("jvmTest") {
            dependencies {
                implementation(kotlin("test"))
                implementation(libs.kotlinx.coroutines.test)
            }
        }
    }
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.abi.ExperimentalAbiValidation

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
}

// The module system's own vocabulary, which belongs to no layer above it. A version says whether a module built
// against an API can run against the one present, and that question is the same for a window host, a pack source and
// a widget alike. It lived in :widget-model, which made the window host depend on the widget kernel to say what
// version it was, with the layers the wrong way up: everything that draws stands on the host, not the other way.
//
// With it live the rest of the vocabulary: the graph that puts modules in an order and says why one waits, what a
// module provides, requires and uses, and the manifest a loader reads out of an artifact. None of it names a widget,
// a window or anything else a module might be for.
//
// Depends on nothing. Pure data, no Compose, no coroutines, no launcher type.
kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin skips
    // them. Set here, org.gradle.jvm.version matches the JDK 27 modules.
    jvmToolchain(27)

    // Part of what a module jar is compiled against, so its public surface is checked
    // against the dump in api/.
    @OptIn(ExperimentalAbiValidation::class)
    abiValidation()

    jvm()
    android {
        namespace = "dev.hivens.module"
        compileSdk { launcherApi(providers) }
        minSdk = 31
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_25)
        }
    }

    sourceSets {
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

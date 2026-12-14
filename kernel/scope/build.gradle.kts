import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.abi.ExperimentalAbiValidation

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.compose.compiler)
    // Nothing here is serialized, but a settings domain names its KSerializer, so the tests that
    // declare a domain of their own need a generated serializer for the value behind it.
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.android.kmp.library)
}

// The scope tree and the keys answered on it.
//
// A level is the app, a window, a composition or a page. A module declares the source and command keys it
// answers, the level each lives at and the factory that makes it; a level makes what is asked of it, holds
// it for its own life and hands it to whoever reads the key from below. None of that is about widgets: a
// widget is one reader of a key, and a pack source, a look provider and a service are others. This lived
// inside :widget-api, which meant a module that answers two keys and draws nothing still compiled against
// the slot renderer, compose-ui and compose-foundation.
//
// So it stands on the module contract and the services a level carries, and nothing above it. Compose
// enters only as the runtime: the reads are composable and a level holds snapshot state, and there is no
// compose-ui and no layout here.
kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin skips them; set it here
    // so org.gradle.jvm.version matches the JDK 25 modules.
    jvmToolchain(25)

    // A module jar is compiled against this and is refused by version when it changes, so every change
    // to the public surface has to show.
    @OptIn(ExperimentalAbiValidation::class)
    abiValidation()

    // The plumbing the host marker fences off for modules is this module's own.
    compilerOptions {
        optIn.add("dev.hivens.services.HostApi")
    }

    jvm()
    android {
        namespace = "dev.hivens.scope"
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
                // api (not implementation): a source answers in a StateFlow on the public contract.
                api(libs.kotlinx.coroutines.core)
            }
        }

        getByName("jvmSharedMain") {
            dependencies {
                // api (not implementation): what a module declares is a contribution of the module
                // contract, and what it answers before the host is up is handed a BootContext.
                api(project(":kernel:module-api"))
                // api (not implementation): a key says which level it lives at, and a factory is handed
                // the level's services.
                api(project(":kernel:services"))
                implementation(libs.compose.runtime)
                // A level that fails to make or close a source logs it and goes on, since a throw while a
                // frame applies takes the window down.
                implementation(libs.slf4j.api)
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

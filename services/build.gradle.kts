import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.abi.ExperimentalAbiValidation

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
}

// The kernel's services: the kinds of level there are, the services a level carries, the modules
// that declared them and who sees which, the host among the modules. No Compose and no UI, so the
// engine declares its services here the way every module does, and :widget-api builds its levels on
// top.
//
// The scope tree itself is here, in ScopeLevel, and depends on nothing. It said app, window,
// composition and page from inside the widget model, which made the services system ask the widget
// kernel what a level was, with the layers the wrong way up. A source key and a service answer in the
// same levels, and neither of them is a widget.
kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin
    // skips them; set it here so org.gradle.jvm.version matches the JDK 27 modules.
    jvmToolchain(27)

    // Part of what a module jar is compiled against, so its public surface is
    // checked against the dump in api/ the way :widget-api's is.
    @OptIn(ExperimentalAbiValidation::class)
    abiValidation()

    // The plumbing the host marker fences off for modules is this module's own.
    compilerOptions {
        optIn.add("dev.hivens.services.HostApi")
    }

    jvm()
    android {
        namespace = "dev.hivens.services"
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

        getByName("jvmSharedMain") {
            dependencies {
                // api (not implementation): a settings store answers in a StateFlow and a domain names
                // its KSerializer, both on the public contract, so every consumer needs them in hand.
                api(libs.kotlinx.coroutines.core)
                api(libs.kotlinx.serialization.json)
                // A service that fails to close is logged and the rest still close.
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

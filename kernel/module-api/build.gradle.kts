import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.abi.ExperimentalAbiValidation

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
}

// The module contract as a module meets it at run time: who it is, what it provides, requires and
// uses, what it contributes, the words and settings it carries, the files it keeps, and the services
// the host offers every module alike.
//
// It names no widget. The module system is underneath whatever modules are for, and a widget is one
// of the things a module contributes, so the contract cannot know what one is. This lived inside
// :widget-api, which put the module contract on top of the widget contract and let it compile only
// because the widget model carried the module model sideways. Nothing in a build file showed it.
//
// What a key is stays in the widget kernel, and so does the kind of contribution that carries
// widgets: the kernel declares the kinds it takes, as any module does with its own.
//
// No Compose and no UI. Depends on the module system's vocabulary and on the services a level
// carries, and on nothing else of the launcher.
kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin skips them; set it here
    // so org.gradle.jvm.version matches the JDK 25 modules.
    jvmToolchain(25)

    // A module jar is compiled against this and is refused by version when it changes, so every
    // change to the public surface has to show: the dump in api/ is checked by `check`, and
    // updateKotlinAbi rewrites it on purpose.
    @OptIn(ExperimentalAbiValidation::class)
    abiValidation()

    jvm()
    android {
        namespace = "dev.hivens.module.api"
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
                // api (not implementation): a module answers in ApiVersion and waits with a
                // ModuleWait, both on the public contract.
                api(project(":kernel:module-model"))
                // api (not implementation): what a contribution is opened with is a level's services,
                // and a module's own settings are a domain of theirs.
                api(project(":kernel:services"))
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

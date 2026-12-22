import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.android.kmp.library)
}

// The engine: what a launch needs and how it is put together, shared by the desktop
// and Android builds. What only a desktop has (child processes, the secret store,
// other launchers to import from) sits in jvmMain;
// everything else is in jvmSharedMain and asks the host for those through the graph
// (see dev.hivens.launcher.di.launcher).
kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin
    // skips them; set it here so org.gradle.jvm.version matches the JDK 25 modules.
    jvmToolchain(25)

    // The engine declares its services as the host, through the kernel's host plumbing.
    compilerOptions {
        optIn.add("dev.hivens.services.HostApi")
    }
    jvm()
    android {
        namespace = "dev.hivens.launcher"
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
                // The launcher's own name and version, for crash reports, diagnostics and the log.
                implementation(project(":modules:app-information-api"))
                // Where the launcher keeps its files.
                implementation(project(":modules:app-files-api"))
                implementation(project(":artifacts:transfers"))
                implementation(project(":artifacts:file-manifest"))
                implementation(project(":artifacts:http"))
                implementation(project(":artifacts:files"))
                implementation(project(":artifacts:clock"))
                implementation(project(":artifacts:cache"))
                // The one Xodus configuration the caches open their databases from, the same one the pack store uses.
                implementation(project(":artifacts:xodus"))
                implementation(project(":artifacts:redaction"))
                implementation(project(":artifacts:machine"))
                implementation(project(":engine:launch"))
                // The snapshot, the journal and the rollback every change to an installed pack runs inside. api: the
                // updaters take them in their constructors.
                api(project(":engine:pack-apply"))
                // The files of an installed pack, and what its archives say of themselves. api: the installer and the
                // updates name what they work on with their types.
                api(project(":engine:pack-content"))
                api(project(":engine:pack-scan"))
                implementation(project(":engine:client-core"))
                implementation(project(":engine:client-auth"))
                implementation(project(":engine:client-auth-smartycraft"))
                implementation(project(":engine:client-auth-microsoft"))

                // XML for the syndication news channel. jsoup's XML parser resolves no DTD and
                // no external entity, which is what parsing a document from a user-supplied
                // address requires.
                implementation(libs.jsoup)
                // Xodus (JetBrains): pure-JVM embedded KV, backs the disk cache. No JNA/JNI --
                // fits the no-native-in-launcher policy below.
                implementation(libs.xodus.environment)
                // The kernel's services, which the engine declares its own through as the host.
                api(project(":kernel:services"))
                // The ids the host offers its services under, which the module contract carries.
                implementation(project(":kernel:module-api"))
                implementation(libs.slf4j.api)
                // The secret store's contract (SecretVault, VaultConfig). The keyrings behind
                // it are the host's: libvault on the desktop, libvault-android on a phone.
                implementation(libs.libvault.core)
                // MDCContext for tagging launch-flow coroutines with a stable launchId so
                // a multi-launch log dump can be sliced per Play-click. Was a app
                // slf4j-MDC bridge for kotlinx-coroutines lives with the producer of
                // launch-scoped MDC values (LauncherController).
                implementation(libs.kotlinx.coroutines.slf4j)
                // No JNA in client-launcher: Vault keyring and other native bindings
                // here use Project Panama (`java.lang.foreign.*`, JEP 454). The
                // remaining JNA presence in the project lives in app,
                // transitively via filekit (Win32 IFileDialog + GTK fallback); not
                // our dependency to track.

                // Ktor Client & Serialization
                implementation(libs.ktor.client.core)
                implementation(libs.ktor.client.okhttp)
                implementation(libs.ktor.client.content.negotiation)
                implementation(libs.ktor.serialization.json)
            }
        }

        getByName("jvmMain") {
            dependencies {
                // One copy on one data folder, which the boot takes and a restart lets go of.
                implementation(project(":modules:app-instance"))
                // What a start decided about which launcher runs, which a restart leaves out so the installed launcher decides again.
                implementation(project(":modules:update-sets"))
                implementation(libs.commons.compress)
                implementation(libs.jbsdiff)
                // The secret store the desktop opens: libvault's OS keyring tier with its
                // own encrypted-file fallback under it, which is the only credential store
                // the launcher has.
                implementation(libs.libvault)
            }
        }

        getByName("jvmTest") {
            dependencies {
                implementation(kotlin("test"))
                // Who this application is: what the code under test reads, answered the way an assembly answers it.
                runtimeOnly(project(":modules:app-information"))
                runtimeOnly(project(":modules:app-files"))
                // The store the graph test puts in a temporary folder in place of the one the assembly finds.
                implementation(project(":modules:pack-store-xodus"))
                implementation(libs.ktor.client.mock)
                implementation(libs.okhttp.tls)
                implementation(libs.kotlinx.coroutines.test)
                implementation(libs.mockk)
                implementation(libs.slf4j.simple)

                // MockClientFactory and other test utilities from client-core
                implementation(project(":engine:client-core-testing"))
            }
        }
    }
}

// The `smoke` tag is a dev probe against smartycraft.ru itself, so it needs
// explicit operator intent before it fires and never runs with the ordinary set.
tasks.named<Test>("jvmTest") {
    useJUnitPlatform {
        excludeTags("smoke")
    }
    // libvault binds the OS keyring through Panama, and the symbol lookup happens
    // as the tier is opened. Without this flag Linker.nativeLinker().downcallHandle
    // throws IllegalCallerException on JDK 22+. The same flag is baked into the
    // AppImage AppRun via scripts/build-appimage.sh so production runs have it.
    jvmArgs("--enable-native-access=ALL-UNNAMED")
}


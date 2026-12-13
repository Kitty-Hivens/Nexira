import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.android.kmp.library)
}

// The engine: what a launch needs and how it is put together, shared by the desktop
// and Android builds. What only a desktop has (child processes, the OS keyrings, the
// single-instance lock, self-update, other launchers to import from) sits in jvmMain;
// everything else is in jvmSharedMain and asks the host for those through the graph
// (see dev.hivens.launcher.di.launcher).
kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin
    // skips them; set it here so org.gradle.jvm.version matches the JDK 27 modules.
    jvmToolchain(27)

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
                implementation(project(":artifacts:transfers"))
                implementation(project(":artifacts:file-manifest"))
                implementation(project(":artifacts:http"))
                implementation(project(":artifacts:files"))
                implementation(project(":artifacts:read-only-stores"))
                implementation(project(":artifacts:clock"))
                implementation(project(":artifacts:cache"))
                implementation(project(":artifacts:redaction"))
                implementation(project(":artifacts:machine"))
                implementation(project(":engine:launch"))
                implementation(project(":engine:client-core"))
                implementation(project(":artifacts:client-config"))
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
                implementation(project(":engine:client-update"))
                implementation(libs.commons.compress)
                implementation(libs.jbsdiff)
                // Secret storage: OS keyring + encrypted-file fallback. CredentialsManager
                // delegates to it; the in-tree IKeyringStorage + native impls are retained
                // one release for the migration shim, then deleted.
                implementation(libs.libvault)
            }
        }

        getByName("jvmTest") {
            dependencies {
                implementation(kotlin("test"))
                // Who this application is: what the code under test reads, answered the way an assembly answers it.
                runtimeOnly(project(":modules:app-information"))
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

// Tags that the regular `tasks.test` set must NEVER run. The dev/maintenance
// probes attached to these tags hit real external systems (smartycraft.ru
// for `smoke`, the developer's Secret Service daemon for `live-keyring`,
// real Windows Credential Manager for `live-windows-keyring`) and need
// explicit operator intent before they fire. Each entry corresponds to a
// dedicated registering Test task below; adding a new live-probe should
// add its tag here AND its registering call -- the registerLiveProbeTask
// helper keeps that link visible.
//
// Note: JUnit Jupiter tag expressions support `|`, `&`, `!` but NOT glob
// wildcards. If the live-probe list grows large enough that the literal
// enumeration becomes maintenance load, the right next step is to re-tag
// every probe with a shared `live` tag (plus its specific subtag) so this
// list collapses to `excludeTags("smoke", "live")` -- not worth doing
// pre-emptively at two entries.
val excludedTestTags = listOf("smoke", "live-keyring", "live-windows-keyring")

tasks.named<Test>("jvmTest") {
    useJUnitPlatform {
        excludeTags(*excludedTestTags.toTypedArray())
    }
    // Vault unit tests construct LinuxLibsecretKeyringStorage even when
    // isAvailable() ends up false, and Panama symbol lookup happens at
    // construction time. Without this flag, Linker.nativeLinker().downcallHandle
    // throws IllegalCallerException on JDK 22+. The same flag is baked into the
    // AppImage AppRun via scripts/build-appimage.sh so production runs have it.
    jvmArgs("--enable-native-access=ALL-UNNAMED")
}

// Registers a live-probe Test task. All live probes share the same shape
// (single tag include, Panama --enable-native-access, always-run output
// policy, post-:test ordering); the helper exists to keep that shape in
// one place. Probes themselves are skipped at the @BeforeAll level via
// assumeTrue() when the required external resource is unavailable -- so
// running on the wrong OS or without the daemon installed is a green skip,
// not a failure.
fun registerLiveProbeTask(taskName: String, tag: String, taskDescription: String): TaskProvider<Test> =
    tasks.register<Test>(taskName) {
        description = taskDescription
        group = "verification"
        val tests = kotlin.jvm().compilations.getByName("test")
        testClassesDirs = tests.output.classesDirs
        classpath = tests.output.allOutputs + (tests.runtimeDependencyFiles ?: files())
        useJUnitPlatform {
            includeTags(tag)
        }
        jvmArgs("--enable-native-access=ALL-UNNAMED")
        outputs.upToDateWhen { false }
        shouldRunAfter(tasks.named("jvmTest"))
    }

@Suppress("unused") // Gradle task wiring -- accessed via `./gradlew liveKeyringTest`
val liveKeyringTest: TaskProvider<Test> = registerLiveProbeTask(
    taskName = "liveKeyringTest",
    tag = "live-keyring",
    taskDescription = "Runs the LinuxLibsecretKeyringStorage live probe against the local Secret Service daemon.",
)

@Suppress("unused") // Gradle task wiring -- accessed via `./gradlew liveWindowsKeyringTest`
val liveWindowsKeyringTest: TaskProvider<Test> = registerLiveProbeTask(
    taskName = "liveWindowsKeyringTest",
    tag = "live-windows-keyring",
    taskDescription = "Runs WindowsCredentialManagerKeyringStorage live probe against the local Credential Manager service.",
)


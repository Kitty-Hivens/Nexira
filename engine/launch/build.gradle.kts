import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    // The profiles a loader and the version manifests arrive as are read with it, and an instance's heap profile
    // is written with it.
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.android.kmp.library)
}

// Starting a game and following it, as a part of its own.
//
// What is here so far is the vocabulary: where a launch stands, why one cannot start, what went wrong, what work
// holds an instance while its files are rewritten, and the handle a running game is held by. No localized text and
// no Compose: a stage is a code and a failure is a case, and whoever shows one resolves it against its own words.
// The handle is why this is not an API artifact: a running process is behaviour, and an API carries none.
//
// The machinery follows: the controller, the game host, the command built for the JVM, the natives, and the
// provisioning of the runtime a loader resolves. Once it is here this becomes a module with an API and keys of its
// own, and what a pack launch looks like moves out of the packs API into it. Until then it is an ordinary project
// the engine and the packs both depend on, which is what the vocabulary already was inside the engine.
kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin skips them; set it here so
    // org.gradle.jvm.version matches the JDK 25 modules.
    jvmToolchain(25)
    jvm()
    android {
        namespace = "dev.hivens.launch"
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
                // api, not implementation: which instances are busy and where a launch stands are published as
                // StateFlows, so a caller sees the type.
                api(libs.kotlinx.coroutines.core)
                // Who started the game, which it is told as the launcher's brand and version.
                implementation(project(":modules:app-information-api"))

                // What a pack is, as the record the launch is handed: its runtime settings, the manifest snapshot
                // the command is built from, and the session the game runs as. The engine still keeps those.
                // Its own API, and the kernel it declares a key into: what a module is, the scope a key lives at,
                // and the services the host hands it.
                api(project(":engine:launch-api"))
                implementation(project(":kernel:scope"))

                implementation(project(":artifacts:action-ring"))
                api(project(":engine:client-core"))
                // The rule `mods/` is held to before a bound launch. api: the controller takes it in its constructor.
                api(project(":engine:pack-content"))
                implementation(project(":artifacts:files"))
                implementation(project(":artifacts:http"))
                implementation(project(":artifacts:transfers"))
                implementation(project(":artifacts:machine"))
                implementation(project(":artifacts:jvm-args"))
                implementation(project(":artifacts:redaction"))
                // Where a server stands that an older game is told to go to.
                implementation(project(":artifacts:server-address"))
                // A launch bound to a server mints its session right before the spawn, so it asks the sign-in.
                implementation(project(":modules:account-sessions-api"))

                implementation(libs.slf4j.api)
                // Every line of one launch carries its own tag across each dispatcher hop, so a log can be sliced
                // per play click.
                implementation(libs.kotlinx.coroutines.slf4j)
                implementation(libs.kotlinx.serialization.json)
                // The runtime is provisioned over HTTP: Mojang's CDN, the loaders' and the JDK sources.
                implementation(libs.ktor.client.core)
                // A JDK arrives as a zip or a tar.gz, and a loader's installer as a jar.
                implementation(libs.commons.compress)
            }
        }

        getByName("jvmTest") {
            dependencies {
                implementation(kotlin("test"))
                // Who this application is: what the code under test reads, answered the way an assembly answers it.
                runtimeOnly(project(":modules:app-information"))
                implementation(libs.kotlinx.coroutines.test)
                implementation(libs.mockk)
                implementation(libs.slf4j.simple)
                implementation(libs.ktor.client.mock)
                implementation(project(":engine:client-core-testing"))
            }
        }
    }
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

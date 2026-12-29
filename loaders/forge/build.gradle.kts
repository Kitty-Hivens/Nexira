import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    // The profile its meta service or its installer answers with, and what is kept of one once resolved.
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.android.kmp.library)
}

// Forge and NeoForge as mod loaders of the launcher, in both of Forge's eras.
//
// Up to Minecraft 1.12.2 Forge launches through launchwrapper and needs no install step at all: the vanilla client
// plus the forge libraries is the whole runtime. From 1.13, and for every NeoForge, the loader's own processors
// patch the client jar, which is too large and too version-volatile to reimplement, so the official installer is
// run headless and what it produces is consumed. The two eras are two contributions under the one name a manifest
// spells, and NeoForge is a third beside them: it is installed the same way and shares the machinery, which is why
// it is here rather than in a module of its own.
//
// It depends on the launch API and nothing of the launcher: the installer is run by what the launch hands it,
// which only a host that can start a process supplies. Nothing compiles against it, so it has no API artifact of
// its own.
kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin skips
    // them. Set here, org.gradle.jvm.version matches the JDK 25 modules.
    jvmToolchain(25)

    jvm()
    android {
        namespace = "dev.hivens.loader.forge"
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
                implementation(project(":engine:launch-api"))
                implementation(project(":loaders:kit"))
                // The host's rules name, for the libraries a version json lists per platform.
                implementation(project(":artifacts:machine"))
                // What the installer wrote, read and placed: a tree deleted, a file read and written, a path held
                // inside the folder the installer owns.
                implementation(project(":artifacts:files"))
                implementation(libs.kotlinx.coroutines.core)
                implementation(libs.kotlinx.serialization.json)
                implementation(libs.slf4j.api)
            }
        }

        getByName("jvmTest") {
            dependencies {
                implementation(kotlin("test"))
                implementation(libs.kotlinx.coroutines.test)
                implementation(libs.kotlinx.serialization.json)
                // The loader is stood up on what the launcher itself opens it with, over a mock engine: the
                // channel and the kept folder under test are the ones it will be handed.
                implementation(project(":engine:launch"))
                implementation(project(":artifacts:http"))
                implementation(project(":artifacts:transfers"))
                implementation(libs.ktor.client.core)
                implementation(libs.ktor.client.mock)
                implementation(project(":engine:client-core-testing"))
            }
        }
    }
}

// A tweaker that runs in the game, which is Java 8 there, so it is compiled apart from the module and carried as a jar.
// The declarations of launchwrapper it is compiled against stay out: the game has the real ones.
val compileTweaker = tasks.register<JavaCompile>("compileTweaker") {
    source("src/tweaker/java")
    classpath = files()
    destinationDirectory.set(layout.buildDirectory.dir("tweaker/classes"))
    options.release.set(8)
}
val tweakerJar = tasks.register<Jar>("tweakerJar") {
    from(compileTweaker) { include("dev/**") }
    archiveFileName.set("forge-tweaker.jar")
    destinationDirectory.set(layout.buildDirectory.dir("tweaker/jar"))
    isPreserveFileTimestamps = false
    isReproducibleFileOrder = true
}
val bundleTweaker = tasks.register<Sync>("bundleTweaker") {
    from(tweakerJar) { into("dev/hivens/loader/forge") }
    into(layout.buildDirectory.dir("tweaker/resources"))
}
kotlin.sourceSets.named("jvmSharedMain") { resources.srcDir(bundleTweaker) }

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

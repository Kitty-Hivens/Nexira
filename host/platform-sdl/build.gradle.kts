plugins {
    id("nexira.module")
    alias(libs.plugins.kotlin.jvm)
}

/** How LWJGL names its native libraries for the machine this runs on. */
val hostNatives: String = run {
    val os = System.getProperty("os.name").lowercase()
    val arm64 = System.getProperty("os.arch").lowercase() in setOf("aarch64", "arm64")
    val system = when {
        os.contains("windows") -> "windows"
        os.contains("mac") -> "macos"
        os.contains("linux") -> "linux"
        else -> error("LWJGL is brought for Windows, macOS and Linux here, and this is '$os'")
    }
    if (arm64) "natives-$system-arm64" else "natives-$system"
}

// SDL3 answering the platform contract: it owns the thread, pumps the events and hands out the frames, and says
// nothing about what a window is or how it is drawn into. Those are contracts of their own with providers of their
// own, and the root build fails if this one names any of them.
//
// Desktop only. SDL runs on Android too, through an activity that owns the native loop, which is a provider of its
// own rather than another target of this one.
dependencies {
    api(project(":host:platform-api"))
    // Who this application is, which the windowing system tells the desktop: the Wayland app_id and the X11
    // WM_CLASS. A contract, not a provider, and the one that holds the name nobody else should repeat.
    implementation(project(":modules:app-information-api"))
    // The one scancode table, shared with whatever answers the input contract. A copy in each would be two tables
    // drifting in silence; see that module for why it is not a provider.
    implementation(project(":host:sdl-keys"))
    implementation(libs.lwjgl.core)
    implementation(libs.lwjgl.sdl)
    implementation(libs.slf4j.api)

    // The library of the machine that builds, which is the one a developer runs on and the one a release is for: every
    // package is built on the system it is meant for, and nothing after this drops a foreign one.
    runtimeOnly(variantOf(libs.lwjgl.core) { classifier(hostNatives) })
    runtimeOnly(variantOf(libs.lwjgl.sdl) { classifier(hostNatives) })

    testImplementation(kotlin("test"))
}

kotlin {
    jvmToolchain(25)
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    // The ordinary tests ask nothing of the desktop they run on. The live probes are the ones that need a real one.
    if (providers.environmentVariable("NEXIRA_SDL_PROBE").orNull == null) environment("SDL_VIDEO_DRIVER", "dummy")
}

// What this module says about itself, written into its artifact so a loader that never saw this
// project can read what it answers to and what it needs. See nexira.module.
module {
    id = "nexira.platform.sdl"
    provides("nexira.platform" to "1.2")
    requires("nexira.platform.api" to "1.0")
}

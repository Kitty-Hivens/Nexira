plugins {
    id("nexira.module")
    alias(libs.plugins.kotlin.jvm)
}

// SDL3 answering the window contract. It opens windows, keeps what the platform says about each of them, and asks
// the window manager to move and resize the ones that draw their own frame. It draws nothing: what goes inside a
// window is the drawing target's contract and the scene's.
//
// It names the platform's CONTRACT and never platform-sdl, which the root build enforces: this provider would work
// against any other pump that answers the same contract.
dependencies {
    api(project(":host:window-api"))
    implementation(libs.lwjgl.core)
    implementation(libs.lwjgl.sdl)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.slf4j.api)

    testImplementation(kotlin("test"))
    testImplementation(libs.kotlinx.coroutines.test)
    // The live probe needs a pump to open a window against, and only there: this provider's own code names the
    // platform's contract alone, which the root build holds it to.
    testImplementation(project(":host:platform-sdl"))
}

kotlin {
    jvmToolchain(25)
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

// What this module says about itself, written into its artifact so a loader that never saw this
// project can read what it answers to and what it needs. See nexira.module.
module {
    id = "nexira.window.sdl"
    provides("nexira.window" to "1.1")
    requires("nexira.window.api" to "1.0", "nexira.platform" to "1.0")
}

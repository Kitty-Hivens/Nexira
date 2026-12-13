plugins {
    id("nexira.module")
    alias(libs.plugins.kotlin.jvm)
}

// Skia over an OpenGL context on an SDL window, answering the drawing contract.
//
// This is the one module in the host layer that holds two libraries at once, SDL's GL calls and Skia's, because the
// bridge between them is exactly what it is for: Skia is handed SDL's own way of finding GL functions, and draws
// into the framebuffer the window already has. Nothing above it knows either library.
dependencies {
    api(project(":host:draw-target-api"))
    implementation(libs.lwjgl.core)
    implementation(libs.lwjgl.sdl)
    implementation(libs.slf4j.api)

    // compileOnly, like the contract: the copy of Skia that runs is Compose's. See the catalog.
    compileOnly(libs.skiko.awt)

    testImplementation(kotlin("test"))
    testImplementation(libs.skiko.awt)
    // Only a test draws without Compose on the path, so only a test has to bring Skia's own natives.
    testRuntimeOnly(libs.skiko.awt.runtime)
    // The live probe needs a window to draw into and a pump to run against, and only there.
    testImplementation(project(":host:platform-sdl"))
    testImplementation(project(":host:window-sdl"))
}

kotlin {
    jvmToolchain(27)
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

// What this module says about itself, written into its artifact so a loader that never saw this
// project can read what it answers to and what it needs. See nexira.module.
module {
    id = "nexira.draw.gl"
    provides("nexira.draw" to "1.0")
    requires("nexira.draw.api" to "1.0", "nexira.platform" to "1.0")
}

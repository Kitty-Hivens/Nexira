plugins {
    id("nexira.module")
    alias(libs.plugins.kotlin.jvm)
}

// Drawing with the processor, into the window's own surface, for a machine that cannot draw with its GPU.
//
// The floor under the drawing contract. A desktop with no graphics driver installed, a virtual machine, a remote
// session: there the system's OpenGL is the one it has shipped since the nineties, too old for Skia to use, and the
// launcher that only knew how to draw through a GPU did not start at all. Measured on Windows 11 with no driver:
// the context is created, and Skia then refuses to assemble an interface over it.
//
// It costs what it sounds like: every pixel is drawn by the processor. That is the price of starting at all, and the
// assembly only reaches for this when the GPU path has already been found wanting.
dependencies {
    api(project(":host:draw-target-api"))
    implementation(libs.lwjgl.core)
    implementation(libs.lwjgl.sdl)
    implementation(libs.slf4j.api)
    // compileOnly: the copy of Skia that RUNS is the one Compose brings, and two copies in one process is a crash
    // with no useful stack, which is the same reason the contract names it that way.
    compileOnly(libs.skiko.awt)

    testImplementation(kotlin("test"))
    testImplementation(libs.skiko.awt)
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
    id = "nexira.draw.software"
    provides("nexira.draw" to "1.0")
    requires("nexira.draw.api" to "1.0", "nexira.platform" to "1.0")
}

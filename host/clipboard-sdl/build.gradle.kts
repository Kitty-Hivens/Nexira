plugins {
    id("nexira.module")
    alias(libs.plugins.kotlin.jvm)
}

// SDL3 answering the clipboard contract. On Wayland this is the compositor's own data device, which is the point:
// the clipboard Compose reaches for by itself on the desktop is AWT's, and AWT's goes through XWayland.
dependencies {
    api(project(":host:clipboard-api"))
    implementation(project(":host:platform-api"))
    implementation(libs.lwjgl.core)
    implementation(libs.lwjgl.sdl)

    testImplementation(kotlin("test"))
    testImplementation(project(":host:platform-sdl"))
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
    id = "nexira.clipboard.sdl"
    provides("nexira.clipboard" to "1.0")
    requires("nexira.clipboard.api" to "1.0", "nexira.platform" to "1.0")
}

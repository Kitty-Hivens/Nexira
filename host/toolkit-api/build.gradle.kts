plugins {
    id("nexira.module")
    alias(libs.plugins.kotlin.jvm)
}

// How the launcher draws at all: the contract a graphics stack answers.
//
// It names the window, the drawing target and the platform's events, which are contracts, and no graphics stack of
// anybody's. That is the whole reason it exists, so its test asserts it: Compose is as foreign here as SDL is.
dependencies {
    api(project(":host:platform-api"))
    api(project(":host:window-api"))
    api(project(":host:draw-target-api"))
    api(libs.kotlinx.coroutines.core)

    testImplementation(kotlin("test"))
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
    id = "nexira.toolkit.api"
    provides("nexira.toolkit.api" to "1.1")
    requires("nexira.platform.api" to "1.0", "nexira.window.api" to "2.0", "nexira.draw.api" to "1.0")
}

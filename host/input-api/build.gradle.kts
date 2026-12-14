plugins {
    id("nexira.module")
    alias(libs.plugins.kotlin.jvm)
}

// Asking the input devices what they are doing now, and telling the pointer where to be.
//
// The other side of the platform's events: the pump says what happened, this says what is. It names the platform's
// vocabulary and nothing else, so no way of drawing is baked into it.
dependencies {
    api(project(":host:platform-api"))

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
    id = "nexira.input.api"
    provides("nexira.input.api" to "1.1")
    requires("nexira.platform.api" to "1.0")
}

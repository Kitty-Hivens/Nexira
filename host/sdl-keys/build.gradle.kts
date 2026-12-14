plugins {
    id("nexira.module")
    alias(libs.plugins.kotlin.jvm)
}

// The one table turning SDL's scancodes into this launcher's keys, and back.
//
// NOT a provider: it answers no contract. It exists because two providers need the same table and a provider may not
// depend on another, so a copy in each would be two tables drifting in silence. A third artifact both depend on is
// what the module rules say to do with a thing two modules need and neither owns.
dependencies {
    api(project(":host:platform-api"))
    implementation(libs.lwjgl.sdl)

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
    id = "nexira.sdl.keys"
    provides("nexira.sdl.keys" to "1.0")
    requires("nexira.platform.api" to "1.0")
}

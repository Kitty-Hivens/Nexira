plugins {
    id("nexira.module")
    alias(libs.plugins.kotlin.jvm)
}

// SDL3 answering the text input contract: the switch that decides whether typed characters are reported at all, and
// where an input method puts its candidates.
dependencies {
    api(project(":host:text-input-api"))
    implementation(libs.lwjgl.core)
    implementation(libs.lwjgl.sdl)
    implementation(libs.slf4j.api)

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
    id = "nexira.textinput.sdl"
    provides("nexira.textinput" to "1.0")
    requires("nexira.textinput.api" to "1.0", "nexira.platform" to "1.0")
}

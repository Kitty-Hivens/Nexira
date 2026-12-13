plugins {
    id("nexira.module")
    alias(libs.plugins.kotlin.jvm)
}

// SDL3 answering the input contract: the keyboard and pointer state SDL already keeps, read rather than copied.
dependencies {
    api(project(":host:input-api"))
    // The one scancode table, shared with the pump. See that module for why it is not a provider.
    implementation(project(":host:sdl-keys"))
    implementation(libs.lwjgl.core)
    implementation(libs.lwjgl.sdl)
    implementation(libs.slf4j.api)

    testImplementation(kotlin("test"))
    // The live probe needs a pump and a window to ask about. Allowed in a test configuration alone, because the only
    // honest check of this provider is asking SDL with a window open.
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
    id = "nexira.input.sdl"
    provides("nexira.input" to "1.0")
    requires("nexira.input.api" to "1.0", "nexira.platform" to "1.0")
}

plugins {
    id("nexira.module")
    alias(libs.plugins.kotlin.jvm)
}

// SDL3 answering the opener contract. SDL_OpenURL is each system's own way of opening an address, which on Linux is
// the desktop portal rather than a browser this launcher picked.
dependencies {
    api(project(":host:opener-api"))
    implementation(libs.lwjgl.core)
    implementation(libs.lwjgl.sdl)
    implementation(libs.slf4j.api)

    testImplementation(kotlin("test"))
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
    id = "nexira.opener.sdl"
    provides("nexira.opener" to "1.0")
    requires("nexira.opener.api" to "1.0")
}

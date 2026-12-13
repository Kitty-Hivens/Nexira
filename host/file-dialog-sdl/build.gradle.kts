plugins {
    id("nexira.module")
    alias(libs.plugins.kotlin.jvm)
}

// SDL3 answering the file dialog contract: the XDG portal on Linux, the system's own dialog elsewhere.
dependencies {
    api(project(":host:file-dialog-api"))
    implementation(libs.lwjgl.core)
    implementation(libs.lwjgl.sdl)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.slf4j.api)

    testImplementation(kotlin("test"))
    testImplementation(libs.kotlinx.coroutines.test)
    // The live probe needs a pump to open a dialog against. Allowed in a test configuration alone.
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
    id = "nexira.filedialog.sdl"
    provides("nexira.filedialog" to "1.0")
    requires("nexira.filedialog.api" to "1.0", "nexira.platform" to "1.0")
}

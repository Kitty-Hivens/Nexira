plugins {
    id("nexira.module")
    alias(libs.plugins.kotlin.jvm)
}

// Asking the person for a file, a folder or somewhere to save, through whatever dialog their system draws.
//
// It names the platform's window handle and nothing else of ours. A dialog belongs to the windowing system, so this
// is the same kind of contract as the window's, and an assembly that draws nothing can leave it out.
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
    id = "nexira.filedialog.api"
    provides("nexira.filedialog.api" to "1.1")
    requires("nexira.platform.api" to "1.0")
}

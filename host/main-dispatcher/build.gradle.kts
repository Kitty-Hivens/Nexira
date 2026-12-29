plugins {
    id("nexira.module")
    alias(libs.plugins.kotlin.jvm)
}

// kotlinx's Dispatchers.Main on the platform's thread. Without it Dispatchers.Main on the desktop is whatever
// kotlinx finds on the class path, which with kotlinx-coroutines-swing is the AWT event thread.
dependencies {
    implementation(project(":host:platform-api"))
    implementation(libs.kotlinx.coroutines.core)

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
    id = "nexira.main.dispatcher"
    requires("nexira.platform.api" to "1.0")
}

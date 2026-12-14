plugins {
    id("nexira.module")
    alias(libs.plugins.kotlin.jvm)
}

// SDL3 answering the cursor contract, from the set the person's desktop theme supplies.
dependencies {
    api(project(":host:cursor-api"))
    implementation(project(":host:platform-api"))
    implementation(libs.lwjgl.core)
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
    id = "nexira.cursor.sdl"
    provides("nexira.cursor" to "1.0")
    requires("nexira.cursor.api" to "1.0", "nexira.platform" to "1.0")
}

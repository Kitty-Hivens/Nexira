plugins {
    id("nexira.module")
    alias(libs.plugins.kotlin.jvm)
}

// What the person last copied. Text alone, and nothing of anybody's windowing system: the contract names no type at
// all beyond a String, which is the one thing every clipboard on every system agrees about.
dependencies {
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
    id = "nexira.clipboard.api"
    provides("nexira.clipboard.api" to "1.0")
}

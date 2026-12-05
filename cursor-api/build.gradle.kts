plugins {
    id("nexira.module")
    alias(libs.plugins.kotlin.jvm)
}

// The shape the pointer wears, as the desktop draws it. Asked for by meaning, so the person's own cursor theme is
// what the person sees. Not the look's cursor axis, which answers what a widget shows; see the contract.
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
    id = "nexira.cursor.api"
    provides("nexira.cursor.api" to "1.0")
}

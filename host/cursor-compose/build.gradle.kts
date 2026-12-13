plugins {
    id("nexira.module")
    alias(libs.plugins.kotlin.jvm)
}

// The cursor contract's shapes as Compose's own pointer type, and the one table that reads them back.
//
// NOT a provider: it answers no contract. It exists because the look's cursor axis names a pointer and the toolkit
// reads one, neither may depend on the other, and a copy of this on each side is two tables drifting in silence. A
// third artifact both depend on is what the module rules say to do with a thing two modules need and neither owns.
dependencies {
    api(project(":host:cursor-api"))
    // The pointer type itself is Compose's, and it is in the signatures here, so it travels with the artifact.
    api(libs.compose.ui)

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
    id = "nexira.cursor.compose"
    provides("nexira.cursor.compose" to "1.0")
    requires("nexira.cursor.api" to "1.1")
}

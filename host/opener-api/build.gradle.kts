plugins {
    id("nexira.module")
    alias(libs.plugins.kotlin.jvm)
}

// Handing an address to the system. Nothing of anybody's desktop here: the contract names a String and a Path, and
// what a browser or a file manager is stays the provider's business.
dependencies {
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
    id = "nexira.opener.api"
    provides("nexira.opener.api" to "1.1")
}

plugins {
    id("nexira.module")
    alias(libs.plugins.kotlin.jvm)
}

// Skia answering the raster codec contract on the desktop: encoded bytes in, straight RGBA or PNG out.
//
// Skia is compileOnly, as everywhere it is named: the copy that runs is the one Compose brings, because two copies
// of Skia in one process crash with no useful stack. Only the tests bring Skia's own natives.
dependencies {
    api(project(":modules:raster-api"))
    implementation(libs.slf4j.api)
    compileOnly(libs.skiko.awt)

    testImplementation(kotlin("test"))
    testImplementation(libs.skiko.awt)
    testRuntimeOnly(libs.skiko.awt.runtime)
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
    id = "nexira.raster.skia"
    provides("nexira.raster" to "1.0")
    requires("nexira.raster.api" to "1.0")
}

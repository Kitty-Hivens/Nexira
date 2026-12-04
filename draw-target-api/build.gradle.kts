plugins {
    alias(libs.plugins.kotlin.jvm)
}

// Somewhere to draw a window's next frame, and the showing of it when the frame is done.
//
// Desktop only for now, and said rather than assumed: Android draws through its own Compose today, and whether it
// ever draws through a scene of ours is the open question of the whole host move. Adding a target there later adds
// to this, it does not change it.
dependencies {
    // compileOnly: the copy of Skia that RUNS is the one Compose brings, and two copies in one process is a crash
    // with no useful stack. Whoever assembles a launcher puts Compose on the path and this finds its Skia there.
    compileOnly(libs.skiko.awt)

    testImplementation(kotlin("test"))
    testImplementation(libs.skiko.awt)
}

kotlin {
    jvmToolchain(27)
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

plugins {
    alias(libs.plugins.kotlin.jvm)
}

// Minecraft's tag format, read and written: what a world's level.dat and a server list are in. It knows no file of the
// game and no part of the launcher.
kotlin {
    jvmToolchain(25)
}

dependencies {
    testImplementation(kotlin("test"))
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

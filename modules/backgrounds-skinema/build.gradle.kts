plugins {
    alias(libs.plugins.kotlin.jvm)
}

// A video wallpaper with sound as a player of the channel, on the desktop. What draws the clip is still the host's and
// comes here next.
kotlin {
    jvmToolchain(25)
}

dependencies {
    api(project(":modules:player-api"))
    api(project(":modules:playback-skinema"))

    testImplementation(kotlin("test"))
    testImplementation(libs.kotlinx.coroutines.test)
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

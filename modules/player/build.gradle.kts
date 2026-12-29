plugins {
    alias(libs.plugins.kotlin.jvm)
}

// The channel: which of the players the modules bring holds it, what it plays and where a command goes. It plays nothing
// itself and names no player.
kotlin {
    jvmToolchain(25)
}

dependencies {
    api(project(":modules:player-api"))
    // An output that goes away, which pauses what plays.
    implementation(project(":host:audio-api"))
    implementation(libs.slf4j.api)

    testImplementation(kotlin("test"))
    testImplementation(libs.kotlinx.coroutines.test)
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

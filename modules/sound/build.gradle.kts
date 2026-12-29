plugins {
    alias(libs.plugins.kotlin.jvm)
}

// Every module's sounds as one stream of the launcher's own, at the person's volume, quiet under music and silent while a game
// runs. Where the stream goes is the audio contract's business, so there is one connection to the sound server for the process.
kotlin {
    jvmToolchain(25)
}

dependencies {
    api(project(":modules:sound-api"))
    api(project(":host:audio-api"))
    api(project(":kernel:module-api"))
    implementation(project(":modules:sessions-api"))
    implementation(project(":modules:player-api"))
    implementation(project(":modules:i18n-api"))
    implementation(libs.slf4j.api)

    testImplementation(kotlin("test"))
    testImplementation(libs.kotlinx.coroutines.test)
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

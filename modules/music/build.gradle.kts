plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

// The music: a queue of the person's files, played one after another on the channel. It names the player and the playback
// contracts and no decoder.
kotlin {
    jvmToolchain(25)
}

dependencies {
    api(project(":modules:player-api"))
    implementation(project(":modules:i18n-api"))
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.slf4j.api)

    testImplementation(kotlin("test"))
    testImplementation(libs.kotlinx.coroutines.test)
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

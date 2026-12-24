plugins {
    alias(libs.plugins.kotlin.jvm)
}

// What plays, in the desktop's own media controls, and their buttons and the media keys back. Through libsound: MPRIS on
// Linux, the system's transport controls on Windows and macOS. A phone shows the same another way.
kotlin {
    jvmToolchain(25)
}

dependencies {
    api(project(":modules:player-api"))
    implementation(project(":modules:app-information-api"))
    implementation(libs.libsound.core)
    implementation(libs.libsound.session)
    implementation(libs.slf4j.api)

    testImplementation(kotlin("test"))
    testImplementation(libs.kotlinx.coroutines.test)
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

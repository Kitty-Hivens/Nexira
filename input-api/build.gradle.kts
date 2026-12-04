plugins {
    alias(libs.plugins.kotlin.jvm)
}

// Asking the input devices what they are doing now, and telling the pointer where to be.
//
// The other side of the platform's events: the pump says what happened, this says what is. It names the platform's
// vocabulary and nothing else, so no way of drawing is baked into it.
dependencies {
    api(project(":platform-api"))

    testImplementation(kotlin("test"))
}

kotlin {
    jvmToolchain(27)
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

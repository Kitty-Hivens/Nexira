plugins {
    alias(libs.plugins.kotlin.jvm)
}

// Turning the system's text entry on and off for a window, and saying where the caret is.
//
// It names the platform's vocabulary and nothing else. In particular it does NOT name whatever draws, although that
// is what drives it: the thing that knows a text field has the focus hands over a window and a rectangle, which are
// both the platform's words, so a text input provider never has to know what a toolkit or a scene is.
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

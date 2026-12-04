plugins {
    alias(libs.plugins.kotlin.jvm)
}

// How the launcher draws at all: the contract a graphics stack answers.
//
// It names the window, the drawing target and the platform's events, which are contracts, and no graphics stack of
// anybody's. That is the whole reason it exists, so its test asserts it: Compose is as foreign here as SDL is.
dependencies {
    api(project(":platform-api"))
    api(project(":window-api"))
    api(project(":draw-target-api"))
    api(libs.kotlinx.coroutines.core)

    testImplementation(kotlin("test"))
}

kotlin {
    jvmToolchain(27)
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

plugins {
    alias(libs.plugins.kotlin.jvm)
}

// SDL3 answering the file dialog contract: the XDG portal on Linux, the system's own dialog elsewhere.
dependencies {
    api(project(":file-dialog-api"))
    implementation(libs.lwjgl.core)
    implementation(libs.lwjgl.sdl)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.slf4j.api)

    testImplementation(kotlin("test"))
    testImplementation(libs.kotlinx.coroutines.test)
    // The live probe needs a pump to open a dialog against. Allowed in a test configuration alone.
    testImplementation(project(":platform-sdl"))
    testImplementation(project(":window-sdl"))
}

kotlin {
    jvmToolchain(27)
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

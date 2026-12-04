plugins {
    alias(libs.plugins.kotlin.jvm)
}

// SDL3 answering the text input contract: the switch that decides whether typed characters are reported at all, and
// where an input method puts its candidates.
dependencies {
    api(project(":text-input-api"))
    implementation(libs.lwjgl.core)
    implementation(libs.lwjgl.sdl)
    implementation(libs.slf4j.api)

    testImplementation(kotlin("test"))
}

kotlin {
    jvmToolchain(27)
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

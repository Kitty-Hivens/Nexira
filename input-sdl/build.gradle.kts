plugins {
    alias(libs.plugins.kotlin.jvm)
}

// SDL3 answering the input contract: the keyboard and pointer state SDL already keeps, read rather than copied.
dependencies {
    api(project(":input-api"))
    // The one scancode table, shared with the pump. See that module for why it is not a provider.
    implementation(project(":sdl-keys"))
    implementation(libs.lwjgl.core)
    implementation(libs.lwjgl.sdl)
    implementation(libs.slf4j.api)

    testImplementation(kotlin("test"))
    // The live probe needs a pump and a window to ask about. Allowed in a test configuration alone, because the only
    // honest check of this provider is asking SDL with a window open.
    testImplementation(project(":platform-sdl"))
    testImplementation(project(":window-sdl"))
}

kotlin {
    jvmToolchain(27)
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

plugins {
    alias(libs.plugins.kotlin.jvm)
}

// SDL3 answering the clipboard contract. On Wayland this is the compositor's own data device, which is the point:
// the clipboard Compose reaches for by itself on the desktop is AWT's, and AWT's goes through XWayland.
dependencies {
    api(project(":clipboard-api"))
    implementation(project(":platform-api"))
    implementation(libs.lwjgl.core)
    implementation(libs.lwjgl.sdl)

    testImplementation(kotlin("test"))
    testImplementation(project(":platform-sdl"))
}

kotlin {
    jvmToolchain(27)
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

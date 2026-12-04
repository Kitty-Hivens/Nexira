plugins {
    alias(libs.plugins.kotlin.jvm)
}

// SDL3 answering the cursor contract, from the set the person's desktop theme supplies.
dependencies {
    api(project(":cursor-api"))
    implementation(project(":platform-api"))
    implementation(libs.lwjgl.core)
    implementation(libs.lwjgl.sdl)

    testImplementation(kotlin("test"))
}

kotlin {
    jvmToolchain(27)
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

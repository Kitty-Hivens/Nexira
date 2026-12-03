plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.compose)
    alias(libs.plugins.kotlin.compose.compiler)
}

// A window with the new interface alone, for working on it live: the village behind, the sky navigation and the
// pack plate over it, the village's layer in front, and nothing of the current shell. Not shipped.
dependencies {
    implementation(project(":village"))
    implementation(project(":sky"))
    implementation(project(":pixel-ui"))
    implementation(project(":places-api"))
    implementation(project(":background-api"))
    // The pixel look's sounds, played through the mixer the launcher will play every module's sounds through.
    implementation(project(":sound"))
    implementation(project(":look:sound-api"))
    implementation(project(":look:sound-pixel"))
    implementation(compose.desktop.currentOs)

    testImplementation(kotlin("test"))
}

tasks.test {
    useJUnitPlatform()
}

compose.desktop {
    application {
        mainClass = "dev.hivens.bench.InterfaceBenchKt"
    }
}

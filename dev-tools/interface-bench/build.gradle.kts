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
    implementation(project(":background-api"))
    implementation(compose.desktop.currentOs)

    testImplementation(kotlin("test"))
}

tasks.test {
    useJUnitPlatform()
}

compose.desktop {
    application {
        mainClass = "hivens.bench.InterfaceBenchKt"
    }
}

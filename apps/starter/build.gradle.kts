plugins {
    application
    alias(libs.plugins.kotlin.jvm)
    id("nexira.native-image")
}

// What the launcher as it was installed runs first: it decides whether the newest set an update made starts instead of
// the launcher it was installed with, hands the start to that set and waits until it draws, and otherwise tells whoever
// started it to start the launcher it carries. It loads nothing of the launcher.
//
// Built as a native binary, so a start after an update costs no second JVM. It is built from the sets, the single copy
// on a data folder and where the application keeps its files, and from nothing else, which is what keeps the image
// small and its metadata short.
dependencies {
    implementation(project(":modules:update-sets"))
    implementation(project(":modules:app-instance"))
    implementation(project(":modules:app-files-api"))
    implementation(project(":modules:app-files"))
    implementation(project(":modules:app-information-api"))
    implementation(project(":modules:app-information"))
    implementation(libs.slf4j.api)
    runtimeOnly(libs.slf4j.simple)

    testImplementation(kotlin("test"))
    // A set is made in a coroutine.
    testImplementation(libs.kotlinx.coroutines.core)
}

kotlin {
    jvmToolchain(25)
}

application {
    mainClass.set("dev.hivens.starter.StarterKt")
}

nativeImage {
    imageName.set("nexira-starter")
    // The binary ships to every machine the launcher does, and a build for a newer processor than the one it runs on
    // ends on its first instruction it lacks. The starter does nothing a newer instruction set would speed up.
    buildArgs.add("-march=compatibility")
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

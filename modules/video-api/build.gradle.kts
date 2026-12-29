import org.jetbrains.kotlin.gradle.dsl.abi.ExperimentalAbiValidation

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.compose)
    alias(libs.plugins.kotlin.compose.compiler)
}

// A playback with a picture: opened from a file, drawn by Compose, and looked into for a preview. It names no decoder, no
// control and no address.
kotlin {
    jvmToolchain(25)

    // A module jar is compiled against this and refused by its version when it
    // changes, so every change to the public surface has to show in the dump in api/.
    @OptIn(ExperimentalAbiValidation::class)
    abiValidation()
}

dependencies {
    implementation(libs.compose.runtime)
    api(libs.compose.ui)
    api(project(":modules:playback-api"))
    api(project(":modules:raster-api"))
    api(project(":kernel:module-model"))
    api(project(":kernel:scope"))
    api(project(":kernel:services"))

    testImplementation(kotlin("test"))
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    // What a module build stamps into its manifest, for the test that holds it equal to VideoApi.VERSION.
    systemProperty("nexira.videoApi", providers.gradleProperty("nexira.videoApi").get())
}

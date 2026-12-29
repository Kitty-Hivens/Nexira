import org.jetbrains.kotlin.gradle.dsl.abi.ExperimentalAbiValidation

plugins {
    alias(libs.plugins.kotlin.jvm)
}

// Playing one file: opened, started, paused, moved, and where it is. What a player is built on. It knows no queue and no
// controls, and names no decoder.
kotlin {
    jvmToolchain(25)

    // A module jar is compiled against this and refused by its version when it
    // changes, so every change to the public surface has to show in the dump in api/.
    @OptIn(ExperimentalAbiValidation::class)
    abiValidation()
}

dependencies {
    api(project(":kernel:module-model"))
    api(libs.kotlinx.coroutines.core)

    testImplementation(kotlin("test"))
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    // What a module build stamps into its manifest, for the test that holds it equal to PlaybackApi.VERSION.
    systemProperty("nexira.playbackApi", providers.gradleProperty("nexira.playbackApi").get())
}

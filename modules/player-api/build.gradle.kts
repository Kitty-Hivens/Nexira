import org.jetbrains.kotlin.gradle.dsl.abi.ExperimentalAbiValidation

plugins {
    alias(libs.plugins.kotlin.jvm)
}

// What another module compiles against to show and drive what is playing, and to be something that plays. Answered by the
// player module, on every platform. It names no decoder and nothing that draws.
kotlin {
    jvmToolchain(25)

    // A module jar is compiled against this and refused by its version when it
    // changes, so every change to the public surface has to show in the dump in api/.
    @OptIn(ExperimentalAbiValidation::class)
    abiValidation()
}

dependencies {
    api(project(":modules:playback-api"))
    api(project(":kernel:module-api"))
    api(project(":kernel:module-model"))
    api(project(":kernel:scope"))
    api(project(":kernel:services"))
    api(libs.kotlinx.coroutines.core)

    testImplementation(kotlin("test"))
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    // What a module build stamps into its manifest, for the test that holds it equal to PlayerApi.VERSION.
    systemProperty("nexira.playerApi", providers.gradleProperty("nexira.playerApi").get())
}

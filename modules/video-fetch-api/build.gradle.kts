import org.jetbrains.kotlin.gradle.dsl.abi.ExperimentalAbiValidation

plugins {
    alias(libs.plugins.kotlin.jvm)
}

// The address of a video as a file on this machine: which addresses are videos, asking for one, how far it got, and what a
// module implements to fetch from another place. It plays nothing.
kotlin {
    jvmToolchain(25)

    // A module jar is compiled against this and refused by its version when it
    // changes, so every change to the public surface has to show in the dump in api/.
    @OptIn(ExperimentalAbiValidation::class)
    abiValidation()
}

dependencies {
    api(project(":kernel:module-api"))
    api(project(":kernel:module-model"))
    api(project(":kernel:scope"))
    api(project(":kernel:services"))

    testImplementation(kotlin("test"))
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    // What a module build stamps into its manifest, for the test that holds it equal to VideoFetchApi.VERSION.
    systemProperty("nexira.videoFetchApi", providers.gradleProperty("nexira.videoFetchApi").get())
}

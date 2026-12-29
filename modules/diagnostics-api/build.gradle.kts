import org.jetbrains.kotlin.gradle.dsl.abi.ExperimentalAbiValidation

plugins {
    alias(libs.plugins.kotlin.jvm)
}

// What a crash report and a diagnostic bundle are to whoever asks for one: an application that fell over, before it has a
// single service, and a page with a button.
kotlin {
    jvmToolchain(25)

    // A module jar is compiled against this and refused by its version when it
    // changes, so every change to the public surface has to show in the dump in api/.
    @OptIn(ExperimentalAbiValidation::class)
    abiValidation()
}

dependencies {
    api(project(":kernel:scope"))
    api(project(":kernel:module-model"))

    testImplementation(kotlin("test"))
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    // What a module build stamps into its manifest, for the test that holds it equal to DiagnosticsApi.VERSION.
    systemProperty("nexira.diagnosticsApi", providers.gradleProperty("nexira.diagnosticsApi").get())
}

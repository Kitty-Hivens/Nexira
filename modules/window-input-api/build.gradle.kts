import org.jetbrains.kotlin.gradle.dsl.abi.ExperimentalAbiValidation

plugins {
    alias(libs.plugins.kotlin.jvm)
}

// What a person does in a window that nothing drawn in it took, and where the pointer is over it, for a module that acts on
// either. The host answers it, since only it sees what the interface left.
kotlin {
    jvmToolchain(25)

    // A module jar is compiled against this and refused by its version when it
    // changes, so every change to the public surface has to show in the dump in api/.
    @OptIn(ExperimentalAbiValidation::class)
    abiValidation()
}

dependencies {
    api(project(":kernel:module-model"))
    api(project(":kernel:scope"))
    api(project(":kernel:services"))
    // The place of a press, as Compose measures one.
    api(libs.compose.ui)

    testImplementation(kotlin("test"))
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    // What a module build stamps into its manifest, for the test that holds it equal to WindowInputApi.VERSION.
    systemProperty("nexira.windowInputApi", providers.gradleProperty("nexira.windowInputApi").get())
}

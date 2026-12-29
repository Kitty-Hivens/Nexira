import org.jetbrains.kotlin.gradle.dsl.abi.ExperimentalAbiValidation

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.compose)
    alias(libs.plugins.kotlin.compose.compiler)
}

// What another module compiles against to bring a look of its own over the interface: an effect the whole of it is drawn
// through, or a field of particles a person places. :modules:decor draws both.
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
    // An effect draws itself and a field names colours, so the contract names Compose.
    api(libs.compose.runtime)
    api(libs.compose.ui)

    testImplementation(kotlin("test"))
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    // What a module build stamps into its manifest, for the test that holds it equal to DecorApi.VERSION.
    systemProperty("nexira.decorApi", providers.gradleProperty("nexira.decorApi").get())
}

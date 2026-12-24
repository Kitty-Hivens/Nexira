import org.jetbrains.kotlin.gradle.dsl.abi.ExperimentalAbiValidation

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.compose)
    alias(libs.plugins.kotlin.compose.compiler)
}

// What another module compiles against to stand in a rail: how the rail marks its active entry, which entry that is, and
// the right rail as whatever opens it from elsewhere sees it. :modules:rails answers it.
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
    api(libs.compose.runtime)
    api(libs.compose.ui)

    testImplementation(kotlin("test"))
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    // What a module build stamps into its manifest, for the test that holds it equal to RailsApi.VERSION.
    systemProperty("nexira.railsApi", providers.gradleProperty("nexira.railsApi").get())
}

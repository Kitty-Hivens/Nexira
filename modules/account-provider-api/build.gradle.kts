import org.jetbrains.kotlin.gradle.dsl.abi.ExperimentalAbiValidation

plugins {
    alias(libs.plugins.kotlin.jvm)
}

// What a module compiles against to bring the accounts of a service: the contract it answers and the plain values in it.
//
// Apart from accounts-api on purpose. That one is what a widget reads and carries no secret, and this one hands a session
// with its tokens, so only what signs somebody in, or plays as somebody, names it.
kotlin {
    jvmToolchain(25)

    // A module jar is compiled against this and refused by its version when it
    // changes, so every change to the public surface has to show in the dump in api/.
    @OptIn(ExperimentalAbiValidation::class)
    abiValidation()
}

dependencies {
    api(project(":kernel:module-api"))
    // How an account looks and how an upload ended, which a provider answers in the accounts' own words.
    api(project(":modules:accounts-api"))

    testImplementation(kotlin("test"))
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    // What a module build stamps into its manifest, for the test that holds it equal to AccountProviderApi.VERSION.
    systemProperty("nexira.accountProviderApi", providers.gradleProperty("nexira.accountProviderApi").get())
}

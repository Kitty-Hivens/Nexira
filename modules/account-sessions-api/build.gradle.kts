import org.jetbrains.kotlin.gradle.dsl.abi.ExperimentalAbiValidation

plugins {
    alias(libs.plugins.kotlin.jvm)
}

// What starts a game as somebody compiles against: asking the accounts who plays, with the session the answer carries.
//
// Apart from account-provider-api, whose reader brings accounts, and from accounts-api, whose reader shows them.
kotlin {
    jvmToolchain(25)

    // A module jar is compiled against this and refused by its version when it
    // changes, so every change to the public surface has to show in the dump in api/.
    @OptIn(ExperimentalAbiValidation::class)
    abiValidation()
}

dependencies {
    // The session itself and what its provider has a game started with.
    api(project(":modules:account-provider-api"))

    testImplementation(kotlin("test"))
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    // What a module build stamps into its manifest, for the test that holds it equal to AccountSessionsApi.VERSION.
    systemProperty("nexira.accountSessionsApi", providers.gradleProperty("nexira.accountSessionsApi").get())
}

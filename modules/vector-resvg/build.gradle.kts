plugins {
    id("nexira.module")
    alias(libs.plugins.kotlin.jvm)
}

// resvg answering the vector contract: a document in, premultiplied pixels out, through java.lang.foreign.
//
// It names no toolkit and no drawing library. The one thing it needs from the rest of the launcher is which
// system it runs on, for the font families a generic name resolves to, which is the machine artifact's subject.
dependencies {
    api(project(":modules:vector-api"))
    implementation(project(":artifacts:machine"))
    implementation(libs.slf4j.api)

    testImplementation(kotlin("test"))
}

kotlin {
    jvmToolchain(25)
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    // The binding is java.lang.foreign, which is restricted: without this the runtime warns on every call and
    // a later release refuses outright. The launcher's own profile carries the same flag.
    jvmArgs("--enable-native-access=ALL-UNNAMED")
    // The live probe needs the library on the machine, which no CI runner has, so it is asked for by name.
    System.getenv("NEXIRA_RESVG_PROBE")?.let { environment("NEXIRA_RESVG_PROBE", it) }
}

// What this module says about itself, written into its artifact so a loader that never saw this
// project can read what it answers to and what it needs. See nexira.module.
module {
    id = "nexira.vector.resvg"
    provides("nexira.vector" to "1.0")
    requires("nexira.vector.api" to "1.0")
}

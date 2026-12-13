plugins {
    id("nexira.module")
    alias(libs.plugins.kotlin.jvm)
}

// libsound answering the audio contract. It holds one connection to the sound server the machine
// runs and hands out a stream per track on it, named, with an icon and a media role, at the depth
// the caller asked for.
//
// It names the audio CONTRACT and never a decoder: what it answers with is skinema's sink type,
// which the contract already carries, so this provider would serve any consumer that speaks it.
//
// JVM only, because libsound is. A platform with another backend answers the same API id with a
// provider of its own, and a build that names none has its decoders open their own lines, which is
// what the contract's null answer means.
dependencies {
    api(project(":host:audio-api"))
    // What a module declares about itself. Named here because nothing else brings it: the contract
    // carries no key, so it reaches nothing of the key machinery that used to pull this in.
    implementation(project(":kernel:module-api"))
    // Whose streams these are.
    implementation(project(":modules:app-information-api"))
    implementation(libs.libsound.core)
    implementation(libs.libsound.audio)
    implementation(libs.slf4j.api)

    testImplementation(kotlin("test"))
    // Whose streams these are, answered the way an assembly answers it.
    testRuntimeOnly(project(":modules:app-information"))
}

kotlin {
    jvmToolchain(27)
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    // The provider's manifest says which version of the contract it answers, and the test holds
    // that equal to what the contract itself declares.
    systemProperty("nexira.audioApi", providers.gradleProperty("nexira.audioApi").get())
}

// What this module says about itself, written into its artifact so a loader that never saw this
// project can read what it answers to and what it needs. See nexira.module.
module {
    id = "nexira.audio.libsound"
    provides("nexira.audio" to "1.0")
    requires("nexira.app.information" to "1.0")
}

plugins {
    alias(libs.plugins.kotlin.jvm)
}

// A stream of the audio API as the sink a skinema player takes. Here, so sound knows nothing of video: whatever plays
// through skinema depends on this, and whatever only makes a sound does not.
kotlin {
    jvmToolchain(25)
}

dependencies {
    api(project(":host:audio-api"))
    api(libs.libsound.core)
    api(libs.skinema.core)

    testImplementation(kotlin("test"))
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

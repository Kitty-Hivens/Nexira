plugins {
    alias(libs.plugins.kotlin.jvm)
}

// Answers the playback API with skinema. The one part of the sound's side that knows a decoder.
kotlin {
    jvmToolchain(25)
}

dependencies {
    api(project(":modules:playback-api"))
    api(project(":kernel:module-api"))
    implementation(project(":host:audio-api"))
    implementation(project(":host:audio-skinema"))
    api(libs.skinema.core)
    implementation(libs.slf4j.api)

    testImplementation(kotlin("test"))
    testImplementation(libs.kotlinx.coroutines.test)
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

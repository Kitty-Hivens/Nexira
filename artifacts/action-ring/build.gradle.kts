plugins {
    alias(libs.plugins.kotlin.jvm)
}

// The last things that happened in this process, for a report that has to say what led up to it. Everybody records into
// it and nobody owns it, so it is no module's.
kotlin {
    jvmToolchain(25)
}

dependencies {
    testImplementation(kotlin("test"))
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

plugins {
    alias(libs.plugins.kotlin.jvm)
}

// One copy of the application on one data folder: the lock a start takes on the folder, the process id beside it for
// a system that cannot read the lock's owner, and the signal a second start leaves so the first comes to the front
// before the second leaves.
//
// The installed launcher, both applications and their restart take it as it is, and nothing reaches it from a jar, so
// it is a module with no contract in front of it and no door. Desktop only: a phone's system keeps one task of an app
// by itself.
dependencies {
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.slf4j.api)

    testImplementation(kotlin("test"))
}

kotlin {
    jvmToolchain(25)
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

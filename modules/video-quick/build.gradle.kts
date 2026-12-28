plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

// Lets the person choose the quicker drawing of a video, in the settings and in the player. The desktop's alone: a phone draws a
// video one way.
kotlin {
    jvmToolchain(25)
}

dependencies {
    api(project(":kernel:module-api"))
    implementation(project(":modules:video-api"))
    implementation(project(":pages:settings-page-api"))
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.serialization.json)

    testImplementation(kotlin("test"))
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

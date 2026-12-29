plugins {
    alias(libs.plugins.kotlin.jvm)
}

// Fetches a video from the page of a video service with yt-dlp, a program of its own that it runs. The desktop's alone: an
// app on a phone may not run one it downloaded.
kotlin {
    jvmToolchain(25)
}

dependencies {
    api(project(":modules:video-fetch-api"))
    implementation(project(":artifacts:transfers"))
    implementation(project(":artifacts:machine"))
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.slf4j.api)

    testImplementation(kotlin("test"))
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

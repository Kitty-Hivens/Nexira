plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

// Keeps the videos fetched for the launcher and fetches the ones that are files. What else can be fetched is brought by
// other modules.
kotlin {
    jvmToolchain(25)
}

dependencies {
    api(project(":modules:video-fetch-api"))
    implementation(project(":artifacts:transfers"))
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.slf4j.api)

    testImplementation(kotlin("test"))
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.ktor.client.mock)
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

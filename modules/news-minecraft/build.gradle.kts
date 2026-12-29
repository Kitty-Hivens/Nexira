plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

// A news channel of the game itself: the releases of the Java edition and its news, from what Mojang publishes for its own
// launcher.
kotlin {
    jvmToolchain(25)
}

dependencies {
    api(project(":modules:news-api"))
    api(project(":kernel:module-api"))
    api(project(":kernel:module-model"))
    api(project(":kernel:services"))
    implementation(project(":artifacts:http"))
    implementation(project(":artifacts:transfers"))
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.core)

    testImplementation(kotlin("test"))
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.ktor.client.mock)
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

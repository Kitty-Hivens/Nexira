plugins {
    alias(libs.plugins.kotlin.jvm)
}

// The worlds and the server list of an installed pack, read from the files the game keeps in the pack's folder, and
// what a server answers when it is asked who plays on it. It answers the worlds API and draws nothing.
kotlin {
    jvmToolchain(25)
}

dependencies {
    api(project(":modules:worlds-api"))
    api(project(":kernel:module-api"))
    api(project(":kernel:module-model"))
    api(project(":kernel:scope"))
    api(project(":kernel:services"))
    implementation(project(":artifacts:nbt"))
    implementation(project(":artifacts:server-address"))
    implementation(project(":modules:app-files-api"))
    implementation(project(":modules:packs-api"))
    implementation(libs.kotlinx.coroutines.core)
    // What a server answers is JSON.
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.slf4j.api)

    testImplementation(kotlin("test"))
    testImplementation(libs.kotlinx.coroutines.test)
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

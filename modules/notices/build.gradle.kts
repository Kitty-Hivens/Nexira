plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

// The notices: the board they are posted on and the history of what was posted. It answers the notices API and draws
// nothing.
kotlin {
    jvmToolchain(25)
}

dependencies {
    api(project(":modules:notices-api"))
    api(project(":kernel:module-api"))
    api(project(":kernel:module-model"))
    api(project(":kernel:scope"))
    api(project(":kernel:services"))
    implementation(project(":artifacts:redaction"))
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.slf4j.api)

    testImplementation(kotlin("test"))
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

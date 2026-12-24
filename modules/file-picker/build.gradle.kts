plugins {
    alias(libs.plugins.kotlin.jvm)
}

// Answers the file picker API on a desktop, with the dialogs the windowing system draws. A phone has a module of its own.
kotlin {
    jvmToolchain(25)
}

dependencies {
    api(project(":modules:file-picker-api"))
    api(project(":kernel:module-api"))
    implementation(project(":modules:system-api"))
    implementation(project(":host:file-dialog-api"))
    implementation(project(":host:platform-api"))
    implementation(libs.slf4j.api)

    testImplementation(kotlin("test"))
    testImplementation(libs.kotlinx.coroutines.test)
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

plugins {
    alias(libs.plugins.kotlin.jvm)
}

// Where a desktop keeps this application's files: the folder each system has for that, under the name the application
// information answers, and moving it to another one the person chose. A phone's system hands its folder out itself.
dependencies {
    api(project(":modules:app-files-api"))
    api(project(":kernel:module-api"))
    implementation(project(":modules:app-information-api"))
    implementation(project(":artifacts:files"))
    implementation(project(":artifacts:machine"))
    implementation(libs.slf4j.api)

    testImplementation(kotlin("test"))
    testRuntimeOnly(project(":modules:app-information"))
}

tasks.test {
    useJUnitPlatform()
}

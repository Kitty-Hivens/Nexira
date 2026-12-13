// What the launcher as it was installed does around the update by sets: hand a start to the newest set an update
// made (SetHandOff), end what an older launcher's whole-file update left behind, and keep the Linux AppImage's menu
// entry. The update itself is the update module's. Desktop only, a plain JVM module.
plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

dependencies {
    implementation(project(":artifacts:files"))
    implementation(project(":artifacts:machine"))
    implementation(project(":engine:client-core"))
    implementation(project(":artifacts:client-config"))

    implementation(libs.kotlinx.serialization.json)
    implementation(libs.slf4j.api)


    // ─── TEST ────────────────────────────────────────────────────────────────
    testImplementation(kotlin("test"))
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.slf4j.simple)

    // The teardown that stops a test's coroutines before its folder goes.
    testImplementation(project(":engine:client-core-testing"))
}

tasks.test {
    useJUnitPlatform()
}

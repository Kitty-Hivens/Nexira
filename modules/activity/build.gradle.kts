plugins {
    alias(libs.plugins.kotlin.jvm)
}

// The list of what the launcher is doing, put together from what every module tells of its own work. It answers the
// activity API and knows no work itself, nor how the list is drawn.
kotlin {
    jvmToolchain(25)
}

dependencies {
    api(project(":modules:activity-api"))
    api(project(":kernel:module-api"))
    api(project(":kernel:module-model"))
    api(project(":kernel:scope"))
    api(project(":kernel:services"))
    api(project(":artifacts:clock"))
    implementation(project(":artifacts:redaction"))
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.slf4j.api)

    testImplementation(kotlin("test"))
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(project(":engine:client-core-testing"))
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

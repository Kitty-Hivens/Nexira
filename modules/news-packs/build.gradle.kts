plugins {
    alias(libs.plugins.kotlin.jvm)
}

// A news channel of the packs a person has: the newest build of each, from the source the pack came from.
kotlin {
    jvmToolchain(25)
}

dependencies {
    api(project(":modules:news-api"))
    api(project(":kernel:module-api"))
    api(project(":kernel:module-model"))
    api(project(":kernel:services"))
    implementation(project(":modules:catalogue-api"))
    implementation(project(":modules:packs-api"))
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.slf4j.api)

    testImplementation(kotlin("test"))
    testImplementation(libs.kotlinx.coroutines.test)
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

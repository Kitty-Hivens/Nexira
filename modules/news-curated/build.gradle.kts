plugins {
    alias(libs.plugins.kotlin.jvm)
}

// A news channel with nothing behind it: a pool of lines that ships with the module, or the person's own in its place.
kotlin {
    jvmToolchain(25)
}

dependencies {
    api(project(":modules:news-api"))
    api(project(":kernel:module-api"))
    api(project(":kernel:module-model"))
    api(project(":kernel:scope"))
    api(project(":kernel:services"))
    implementation(project(":artifacts:files"))
    implementation(libs.kotlinx.coroutines.core)

    testImplementation(kotlin("test"))
    testImplementation(libs.kotlinx.coroutines.test)
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

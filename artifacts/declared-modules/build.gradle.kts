plugins {
    alias(libs.plugins.kotlin.jvm)
}

// The modules an application was built with, read off the class path and made. Every application makes them the same way,
// and nowhere else is a module made by its name, so it is an artifact each takes rather than a copy in each.
kotlin {
    jvmToolchain(25)
}

dependencies {
    // api: a module is what this hands out.
    api(project(":kernel:module-api"))

    testImplementation(kotlin("test"))
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

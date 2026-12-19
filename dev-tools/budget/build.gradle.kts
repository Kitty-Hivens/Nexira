plugins {
    alias(libs.plugins.kotlin.jvm)
}

// Stands in for the application of an assembly, starts the real one and judges what it costs at rest. It is loaded
// beside the launcher's own modules, so everything it needs is there already and nothing is brought along: a second
// copy of a library would be weighed as the launcher's.
dependencies {
    compileOnly(project(":host:platform-api"))

    testImplementation(kotlin("test"))
}

kotlin {
    jvmToolchain(25)
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

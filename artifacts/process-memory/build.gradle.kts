plugins {
    alias(libs.plugins.kotlin.jvm)
}

// What this process costs, measured from inside it: a measurement with no words of its own. What only a desktop's JVM
// can say of itself comes from a reader on the class path, process-memory-hotspot, and is absent without one.
kotlin {
    jvmToolchain(25)
}

dependencies {
    implementation(project(":artifacts:machine"))
    implementation(libs.slf4j.api)

    testImplementation(kotlin("test"))
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

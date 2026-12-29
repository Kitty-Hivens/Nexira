plugins {
    alias(libs.plugins.kotlin.jvm)
}

// What a desktop's JVM says of itself through its management beans, for process-memory to read. Not for a phone, whose
// runtime has none of them.
kotlin {
    jvmToolchain(25)
}

dependencies {
    implementation(project(":artifacts:process-memory"))
    implementation(libs.slf4j.api)

    testImplementation(kotlin("test"))
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

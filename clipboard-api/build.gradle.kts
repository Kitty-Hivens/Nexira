plugins {
    alias(libs.plugins.kotlin.jvm)
}

// What the person last copied. Text alone, and nothing of anybody's windowing system: the contract names no type at
// all beyond a String, which is the one thing every clipboard on every system agrees about.
dependencies {
    testImplementation(kotlin("test"))
}

kotlin {
    jvmToolchain(27)
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

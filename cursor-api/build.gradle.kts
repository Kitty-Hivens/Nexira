plugins {
    alias(libs.plugins.kotlin.jvm)
}

// The shape the pointer wears, as the desktop draws it. Asked for by meaning, so the person's own cursor theme is
// what the person sees. Not the look's cursor axis, which answers what a widget shows; see the contract.
dependencies {
    testImplementation(kotlin("test"))
}

kotlin {
    jvmToolchain(27)
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.compose.compiler)
}

// What the test source sets that draw with :nx-ui share: a render of a component in one theme, the
// thread a scene is drawn on, settling a scene, and typing into one. A module
// of its own because a theme is the colour provider's and :nx-ui knows none, and because
// java-test-fixtures has no equivalent in a Kotlin Multiplatform module. Test-only: never a dependency
// of anything that ships.
dependencies {
    api(project(":ui:nx-ui"))
    api(project(":look:colour-nx-api"))
    api(project(":look:preview"))
    implementation(project(":look:preview-api"))
    implementation(libs.compose.runtime)
    // The scene a test draws in: the launcher's own toolkit on a thread standing in for the platform's.
    api(testFixtures(project(":host:toolkit-compose")))
}

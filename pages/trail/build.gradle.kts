plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.compose)
    alias(libs.plugins.kotlin.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

// Where the person is and how they came there, as a line of pages to go back to, with the arrows. Over the history, and
// each page is called what it says it is.
kotlin {
    jvmToolchain(25)
}

dependencies {
    implementation(libs.compose.runtime)
    api(project(":kernel:widget-api"))
    implementation(project(":pages:pages-api"))
    implementation(project(":pages:history-api"))
    implementation(project(":modules:i18n-api"))
    implementation(project(":ui:nx-ui"))
    implementation(libs.compose.foundation)
    implementation(libs.kotlinx.serialization.json)
    ksp(project(":kernel:widget-processor"))

    testImplementation(kotlin("test"))
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

// The module's registry under a name of its own: two modules emitting the processor's default object would collide on
// the class path and one would lose its widgets.
ksp {
    arg("widgetRegistryPackage", "dev.hivens.trail.generated")
    arg("widgetRegistryName", "TrailWidgetRegistry")
}

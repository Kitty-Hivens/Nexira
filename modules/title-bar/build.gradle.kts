plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.compose)
    alias(libs.plugins.kotlin.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

// The title bar a window that wears no frame of the system's draws for itself: slots, a lane to drag the window by and the
// caption buttons. Over the window's own keys, so it holds no window.
kotlin {
    jvmToolchain(25)
}

dependencies {
    implementation(libs.compose.runtime)
    api(project(":kernel:widget-api"))
    implementation(project(":modules:app-information-api"))
    implementation(project(":modules:rails-api"))
    implementation(project(":modules:i18n-api"))
    implementation(project(":modules:system-api"))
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
    arg("widgetRegistryPackage", "dev.hivens.title.bar.generated")
    arg("widgetRegistryName", "TitleBarWidgetRegistry")
}

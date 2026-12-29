plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.compose)
    alias(libs.plugins.kotlin.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

// The frame a composition is arranged in: the rail of entries, the content between the rails and the panel on the right,
// each a widget with slots, and the entries themselves. It names no page: an entry opens a screen by its id.
kotlin {
    jvmToolchain(25)
}

dependencies {
    implementation(libs.compose.runtime)
    api(project(":kernel:widget-api"))
    api(project(":modules:rails-api"))
    implementation(project(":modules:accounts-api"))
    implementation(project(":modules:console-api"))
    implementation(project(":modules:i18n-api"))
    implementation(project(":modules:system-api"))
    implementation(project(":pages:pages-api"))
    implementation(project(":pages:history-api"))
    implementation(project(":ui:nx-ui"))
    implementation(project(":ui:ui-layers"))
    implementation(libs.compose.foundation)
    implementation(libs.kotlinx.serialization.json)
    ksp(project(":kernel:widget-processor"))

    testImplementation(kotlin("test"))
    testImplementation(project(":ui:nx-ui-testing"))
    testImplementation(project(":look:colour-nx"))
    testImplementation(testFixtures(project(":host:toolkit-compose")))
    testImplementation(compose.desktop.currentOs)
    testImplementation(libs.kotlinx.coroutines.test)
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

// The module's registry under a name of its own: two modules emitting the processor's default object would collide on
// the class path and one would lose its widgets.
ksp {
    arg("widgetRegistryPackage", "dev.hivens.rails.generated")
    arg("widgetRegistryName", "RailsWidgetRegistry")
}

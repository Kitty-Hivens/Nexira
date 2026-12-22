plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.compose)
    alias(libs.plugins.kotlin.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

// What the launcher is doing and what is selected, drawn with the kit. Over the activity API only: what keeps the list is
// another module.
kotlin {
    jvmToolchain(25)
}

dependencies {
    implementation(libs.compose.runtime)
    api(project(":modules:activity-api"))
    api(project(":kernel:widget-api"))
    implementation(project(":modules:i18n-api"))
    implementation(project(":ui:nx-ui"))
    implementation(project(":ui:ui-layers"))
    implementation(libs.compose.foundation)
    // The kit's buttons still name Material's types in their parameters.
    implementation(libs.compose.material3)
    implementation(libs.kotlinx.serialization.json)
    ksp(project(":kernel:widget-processor"))

    testImplementation(kotlin("test"))
    testImplementation(project(":ui:nx-ui-testing"))
    testImplementation(project(":look:colour-nx"))
    // The language module, which serves the module's own words to what the tests draw.
    testImplementation(project(":modules:i18n"))
    testImplementation(testFixtures(project(":host:toolkit-compose")))
    testImplementation(compose.desktop.currentOs)
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

// The module's registry under a name of its own: two modules emitting the processor's default object would collide on
// the class path and one would lose its widgets.
ksp {
    arg("widgetRegistryPackage", "dev.hivens.activity.nx.generated")
    arg("widgetRegistryName", "ActivityNxWidgetRegistry")
}

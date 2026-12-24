plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.compose)
    alias(libs.plugins.kotlin.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

// Decor: the particles that drift where a person puts them, and the effects the whole interface is drawn through. It
// takes both from other modules through the decor API and draws them with the kit.
kotlin {
    jvmToolchain(25)
}

dependencies {
    api(project(":modules:decor-api"))
    api(project(":kernel:widget-api"))
    implementation(project(":modules:i18n-api"))
    implementation(project(":ui:nx-ui"))
    implementation(project(":look:icon-api"))
    implementation(project(":look:motion-api"))
    implementation(libs.compose.runtime)
    implementation(libs.compose.foundation)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.serialization.json)
    ksp(project(":kernel:widget-processor"))

    testImplementation(kotlin("test"))
    testImplementation(project(":ui:nx-ui-testing"))
    testImplementation(project(":look:colour-nx"))
    // What the look says of movement, which an effect is told.
    testImplementation(project(":look:motion-nx"))
    testImplementation(testFixtures(project(":host:toolkit-compose")))
    testImplementation(compose.desktop.currentOs)
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

// The module's registry under a name of its own: two modules emitting the processor's default object would collide on
// the class path and one would lose its widgets.
ksp {
    arg("widgetRegistryPackage", "dev.hivens.decor.generated")
    arg("widgetRegistryName", "DecorWidgetRegistry")
}

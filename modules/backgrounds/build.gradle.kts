plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.compose)
    alias(libs.plugins.kotlin.compose.compiler)
    alias(libs.plugins.ksp)
}

// The background as a module: it answers the background API, keeps the wallpaper's settings, takes a picked file in, and draws
// the wallpaper or the source chosen. Pictures it reads through the raster API. What moves is brought by another module.
kotlin {
    jvmToolchain(25)
}

dependencies {
    implementation(libs.compose.runtime)
    api(project(":modules:background-api"))
    api(project(":kernel:widget-api"))
    implementation(project(":modules:window-input-api"))
    api(project(":kernel:module-api"))
    api(project(":kernel:module-model"))
    api(project(":kernel:scope"))
    api(project(":kernel:services"))
    implementation(project(":modules:file-picker-api"))
    implementation(project(":modules:raster-api"))
    implementation(project(":artifacts:raster-image"))
    // How tall the screens are, which a picture is scaled down to.
    implementation(project(":modules:system-api"))
    // The colours of the wallpaper are told to whatever makes a theme of them.
    implementation(project(":look:colour-nx-api"))
    implementation(project(":ui:nx-ui"))
    implementation(libs.compose.foundation)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.slf4j.api)
    ksp(project(":kernel:widget-processor"))

    testImplementation(kotlin("test"))
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(testFixtures(project(":host:toolkit-compose")))
    testImplementation(compose.desktop.currentOs)
    testRuntimeOnly(project(":modules:raster-skia"))
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

// The module's registry under a name of its own: two modules emitting the processor's default object would collide on
// the class path and one would lose its widgets.
ksp {
    arg("widgetRegistryPackage", "dev.hivens.backgrounds.generated")
    arg("widgetRegistryName", "BackgroundsWidgetRegistry")
}

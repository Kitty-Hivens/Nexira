plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.compose)
    alias(libs.plugins.kotlin.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

// The video player: a video in place on a page or over the window, with its controls. What it plays it is given by the video
// API, and the file by the fetching one, so it names no decoder and reaches no network.
kotlin {
    jvmToolchain(25)
}

dependencies {
    implementation(libs.compose.runtime)
    api(project(":kernel:widget-api"))
    api(project(":modules:media-api"))
    implementation(project(":modules:video-api"))
    implementation(project(":modules:video-fetch-api"))
    implementation(project(":modules:raster-api"))
    implementation(project(":artifacts:raster-image"))
    implementation(project(":modules:i18n-api"))
    // The window it fills the screen with, and the browser an address it cannot play is opened in.
    implementation(project(":modules:system-api"))
    implementation(project(":ui:nx-ui"))
    // The presses on a video are silent.
    implementation(project(":modules:sound-api"))
    // The window's layer the video opens in over everything.
    implementation(project(":ui:ui-layers"))
    implementation(libs.compose.foundation)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.slf4j.api)
    implementation("io.coil-kt.coil3:coil-compose:${libs.versions.coil.get()}") { exclude(group = "org.jetbrains.skiko") }
    ksp(project(":kernel:widget-processor"))

    testImplementation(kotlin("test"))
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(project(":ui:nx-ui-testing"))
    testImplementation(project(":look:colour-nx"))
    // The language module, which serves the module's own words to what the tests draw.
    testImplementation(project(":modules:i18n"))
    testImplementation(compose.desktop.currentOs)
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

// The module's registry under a name of its own: two modules emitting the processor's default object would collide on
// the class path and one would lose its widgets.
ksp {
    arg("widgetRegistryPackage", "dev.hivens.media.player.generated")
    arg("widgetRegistryName", "MediaWidgetRegistry")
}

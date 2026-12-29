import dev.hivens.media.skinemaNatives

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.compose)
    alias(libs.plugins.kotlin.compose.compiler)
    alias(libs.plugins.ksp)
}

// Wallpapers through skinema, on the desktop and on a phone: videos, animations and the pictures only its decoder reads. With
// it, the sound of a wallpaper: its settings, and the player of the channel it is while it is linked.
kotlin {
    jvmToolchain(25)
}

dependencies {
    implementation(libs.compose.runtime)
    api(project(":modules:background-api"))
    api(project(":modules:player-api"))
    api(project(":kernel:widget-api"))
    implementation(project(":modules:raster-api"))
    implementation(project(":artifacts:raster-image"))
    implementation(project(":host:audio-api"))
    implementation(project(":host:audio-skinema"))
    implementation(project(":host:skinema-playback"))
    implementation(project(":host:skinema-picture"))
    implementation(project(":modules:i18n-api"))
    implementation(project(":ui:nx-ui"))
    implementation(libs.compose.foundation)
    implementation(libs.skinema.compose)
    implementation(libs.slf4j.api)
    ksp(project(":kernel:widget-processor"))

    testImplementation(kotlin("test"))
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(compose.desktop.currentOs)
    testRuntimeOnly(project(":modules:raster-skia"))
    skinemaNatives(providers, libs.versions.skinemaNatives.get())?.let { testRuntimeOnly(it) }
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

ksp {
    arg("widgetRegistryPackage", "dev.hivens.backgrounds.skinema.generated")
    arg("widgetRegistryName", "BackgroundsSkinemaWidgetRegistry")
}

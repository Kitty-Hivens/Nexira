plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.compose)
    alias(libs.plugins.kotlin.compose.compiler)
}

// The smallest application there is on our host: one window with an interface in it.
//
// It is here so that a bench draws and does nothing else. The code names contracts, and each of them finds its own
// provider. Which providers those are is the list below and nothing but the list: that is the whole of what putting an
// application together means, and swapping one is a line here.
dependencies {
    // What an interface is written in, which is the application's own choice and so the one thing it names outright.
    api(project(":host:toolkit-compose"))
    api(compose.desktop.currentOs)

    // What modules are brought up with, for an application that stands on some.
    api(project(":kernel:module-api"))
    api(project(":kernel:scope"))
    api(project(":kernel:services"))

    // The person is asked for a file through this, where an application asks.
    api(project(":host:file-dialog-api"))

    implementation(project(":host:app-windows"))
    implementation(project(":host:platform-api"))
    implementation(project(":host:window-api"))
    implementation(project(":host:draw-target-api"))
    implementation(project(":host:cursor-api"))
    implementation(project(":host:clipboard-api"))
    implementation(project(":host:text-input-api"))

    runtimeOnly(project(":host:platform-sdl"))
    runtimeOnly(project(":host:window-sdl"))
    runtimeOnly(project(":host:draw-target-gl"))
    runtimeOnly(project(":host:draw-target-software"))
    runtimeOnly(project(":host:cursor-sdl"))
    runtimeOnly(project(":host:file-dialog-sdl"))
    runtimeOnly(project(":host:clipboard-sdl"))
    runtimeOnly(project(":host:text-input-sdl"))
}

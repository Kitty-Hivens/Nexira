plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.compose)
    alias(libs.plugins.kotlin.compose.compiler)
}

// Mottie, the launcher in Material 3 Expressive: a module that is the application. It names contracts and the modules
// it stands on, never a provider: which of those there are is the assembly's to say, :apps:mottie-desktop on a desktop.
dependencies {
    implementation(compose.desktop.currentOs)
    implementation(libs.compose.material3)
    implementation(libs.androidx.graphics.shapes)
    implementation(project(":engine:client-render3d"))
    // The icon font and the text faces, read off the class path as files.
    runtimeOnly(project(":look:icon-google-rounded"))
    runtimeOnly(project(":look:type-nx"))

    // The window, the loop and what the system answers, as contracts.
    implementation(project(":host:toolkit-compose"))
    implementation(project(":host:app-windows"))
    implementation(project(":host:platform-api"))
    implementation(project(":host:window-api"))
    implementation(project(":host:draw-target-api"))
    implementation(project(":host:cursor-api"))
    implementation(project(":host:clipboard-api"))
    implementation(project(":host:text-input-api"))
    implementation(project(":host:file-dialog-api"))
    implementation(project(":host:opener-api"))

    // The skins and whose they are. Through keys until both answer direct calls, and BroughtUp goes with the keys.
    implementation(project(":kernel:module-api"))
    implementation(project(":kernel:scope"))
    implementation(project(":kernel:services"))
    implementation(project(":modules:wardrobe"))
    implementation(project(":modules:accounts"))
    // What the accounts still ask of the engine: the store of them, the settings, and the channels.
    implementation(project(":engine:client-launcher"))
    implementation(project(":engine:client-auth"))
    implementation(project(":engine:client-core"))
    implementation(project(":artifacts:http"))
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.libvault.core)
    implementation(libs.slf4j.api)

    testImplementation(kotlin("test"))
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

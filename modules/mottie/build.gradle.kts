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
    implementation(project(":engine:client-tray"))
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
    // What went wrong is posted on the board, in the language chosen.
    implementation(project(":modules:notices"))
    implementation(project(":modules:i18n"))
    // The catalogue, and the two it lists: the Hivens mirror and Modrinth.
    implementation(project(":modules:catalogue"))
    implementation(project(":modules:source-mirror"))
    implementation(project(":modules:source-modrinth"))
    implementation(project(":modules:packs-api"))
    implementation(project(":artifacts:pictures"))
    implementation("io.coil-kt.coil3:coil-compose:${libs.versions.coil.get()}") { exclude(group = "org.jetbrains.skiko") }
    // What the accounts still ask of the engine: the settings, and the channels.
    implementation(project(":engine:client-launcher"))
    implementation(project(":engine:pack-apply"))
    implementation(project(":engine:pack-content"))
    implementation(project(":modules:app-instance"))
    // What writes a crash down, found on the class path.
    implementation(project(":modules:diagnostics-api"))
    implementation(project(":engine:client-core"))
    implementation(project(":artifacts:http"))
    implementation(project(":artifacts:transfers"))
    implementation(project(":artifacts:files"))
    // How much memory the machine has, and what of it a game gets where nobody has said.
    implementation(project(":artifacts:machine"))
    implementation(project(":artifacts:jvm-args"))
    implementation(libs.kotlinx.serialization.json)
    implementation(project(":engine:launch"))
    implementation(project(":engine:launch-api"))
    implementation(project(":artifacts:settings-files"))
    implementation(project(":artifacts:declared-modules"))
    implementation(libs.libvault.core)
    implementation(libs.slf4j.api)
    runtimeOnly(libs.logback.classic)

    testImplementation(kotlin("test"))
    testImplementation(testFixtures(project(":host:toolkit-compose")))
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

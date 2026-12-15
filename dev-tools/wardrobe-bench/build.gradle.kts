plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.compose)
    alias(libs.plugins.kotlin.compose.compiler)
}

// The wardrobe drawn anew for a large window, in Material 3 Expressive and nothing of our own kit, with the profile as
// a card over it. A window to be handled, and not a page of the launcher: the toolkit is not chosen. Not shipped.
dependencies {
    implementation(compose.desktop.currentOs)
    implementation(libs.compose.material3)
    implementation(libs.androidx.graphics.shapes)
    implementation(libs.kotlinx.serialization.json)
    implementation(project(":engine:client-render3d"))
    // The icon font and the text faces, read off the class path as files.
    runtimeOnly(project(":look:icon-google-rounded"))
    runtimeOnly(project(":look:type-nx"))

    implementation(project(":host:app-windows"))
    implementation(project(":host:platform-sdl"))
    implementation(project(":host:window-sdl"))
    implementation(project(":host:draw-target-gl"))
    implementation(project(":host:toolkit-compose"))
    implementation(project(":host:text-input-sdl"))
    implementation(project(":host:cursor-sdl"))
}

// A plain JavaExec, because the Compose plugin overwrites the jvmArgs of the task IT registers.
tasks.register<JavaExec>("run") {
    group = "application"
    description = "Opens the wardrobe bench."
    classpath = sourceSets["main"].runtimeClasspath
    mainClass.set("dev.hivens.bench.wardrobe.WardrobeBenchKt")
    jvmArgs("--enable-native-access=ALL-UNNAMED", "-Djava.awt.headless=true")
    args = (project.findProperty("benchArgs") as String?)?.split(" ")?.filter { it.isNotBlank() }.orEmpty()
}

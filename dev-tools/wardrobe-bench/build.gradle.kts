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
    implementation(project(":engine:client-render3d"))
    // The icon font and the text faces, read off the class path as files.
    runtimeOnly(project(":look:icon-google-rounded"))
    runtimeOnly(project(":look:type-nx"))

    // The window, the loop and everything the system answers. The bench draws, and names none of it.
    implementation(project(":dev-tools:mini-app"))

    // The skins and whose they are, through the keys of their modules.
    implementation(project(":modules:wardrobe"))
    implementation(project(":modules:accounts"))
    // Where the files are, and who the application is, which the folder is named after.
    runtimeOnly(project(":modules:app-files"))
    runtimeOnly(project(":modules:app-information"))
    // What the accounts still ask of the engine: the store of them, the settings, and the channels.
    implementation(project(":engine:client-launcher"))
    implementation(project(":engine:client-auth"))
    implementation(project(":engine:client-core"))
    implementation(project(":artifacts:http"))
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.libvault.core)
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

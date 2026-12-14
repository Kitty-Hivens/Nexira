plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.compose)
    alias(libs.plugins.kotlin.compose.compiler)
}

// A window with the new interface alone, for working on it live: the village behind, the sky navigation and the
// pack plate over it, the village's layer in front, and nothing of the current shell. Not shipped.
dependencies {
    implementation(project(":modules:village"))
    implementation(project(":modules:sky"))
    implementation(project(":ui:pixel-ui"))
    implementation(project(":modules:places-api"))
    implementation(project(":modules:background-api"))
    // The pixel look's sounds, played through the mixer the launcher will play every module's sounds through,
    // and out through the one provider of the audio contract. Runtime only, because nothing here names it: the
    // contract finds its provider on the class path, and putting it there is all an assembly does.
    implementation(project(":modules:sound"))
    runtimeOnly(project(":host:audio-libsound"))
    // Who the bench's streams belong to, which the audio provider requires.
    runtimeOnly(project(":modules:app-information"))
    implementation(project(":look:sound-api"))
    implementation(project(":look:sound-pixel"))
    implementation(compose.desktop.currentOs)

    // The SDL host, named the way an assembly names it: every provider it wants, and nothing naming it back. The
    // bench is not a provider, so the root build's rule against a provider depending on another does not reach it.
    implementation(project(":host:app-windows"))
    implementation(project(":host:platform-sdl"))
    implementation(project(":host:window-sdl"))
    implementation(project(":host:draw-target-gl"))
    implementation(project(":host:toolkit-compose"))
    implementation(project(":host:text-input-sdl"))

    testImplementation(kotlin("test"))
}

tasks.test {
    useJUnitPlatform()
}

compose.desktop {
    application {
        mainClass = "dev.hivens.bench.InterfaceBenchKt"
    }
}

// The same bench on the SDL host, beside the AWT one so the two can be put next to each other. A plain JavaExec,
// because the Compose plugin overwrites the jvmArgs of the task IT registers and these flags have to survive.
tasks.register<JavaExec>("runSdl") {
    group = "application"
    description = "Runs the interface bench on the SDL host."
    classpath = sourceSets["main"].runtimeClasspath
    mainClass.set("dev.hivens.bench.InterfaceBenchSdlKt")
    // Panama reaches SDL, and nothing here opens an AWT window: the one AWT type left in the toolkit is an event
    // source that is never shown.
    jvmArgs("--enable-native-access=ALL-UNNAMED", "-Djava.awt.headless=true")
    args = (project.findProperty("benchArgs") as String?)?.split(" ")?.filter { it.isNotBlank() }.orEmpty()
}

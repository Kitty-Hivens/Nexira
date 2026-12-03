plugins {
    kotlin("jvm") version "2.5.0-RC"
    id("org.jetbrains.kotlin.plugin.compose") version "2.5.0-RC"
    id("org.jetbrains.compose") version "1.13.0-rc01"
}

dependencies {
    implementation(compose.desktop.currentOs)
    for (part in listOf("lwjgl", "lwjgl-glfw", "lwjgl-opengl", "lwjgl-sdl")) {
        implementation("org.lwjgl:$part:3.4.3")
        runtimeOnly("org.lwjgl:$part:3.4.3:natives-linux")
    }
}

kotlin { compilerOptions { optIn.add("androidx.compose.ui.InternalComposeUiApi"); optIn.add("androidx.compose.ui.ExperimentalComposeUiApi") } }

for ((name, main) in listOf("runAwt" to "AwtBenchKt", "runGlfw" to "GlfwBenchKt", "runSdl" to "SdlBenchKt")) {
    tasks.register<JavaExec>(name) {
        classpath = sourceSets["main"].runtimeClasspath
        mainClass.set(main)
        if (name == "runSdl") jvmArgs("-Djava.awt.headless=true", "--enable-native-access=ALL-UNNAMED")
    }
}

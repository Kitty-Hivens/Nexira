plugins {
    alias(libs.plugins.kotlin.jvm)
    id("nexira.assembly")
}

// Mottie as it is put together for a desktop: the application, and what answers the contracts it reads. A list and no code.
assembly {
    application = "dev.hivens.mottie.MainKt"
    budgets {
        register("browse") {
            arguments = listOf("--open=browse")
            frames = 1.0
            processor = 10.0
            memory = 280
        }
    }
}

dependencies {
    runtimeOnly(project(":modules:mottie"))

    // Who it is and where its files are. Both are Nexira's for now: the skins and the accounts are the same ones.
    runtimeOnly(project(":modules:app-information"))
    runtimeOnly(project(":modules:app-files"))

    runtimeOnly(project(":host:platform-sdl"))
    runtimeOnly(project(":host:window-sdl"))
    runtimeOnly(project(":host:draw-target-gl"))
    runtimeOnly(project(":host:draw-target-software"))
    runtimeOnly(project(":host:cursor-sdl"))
    runtimeOnly(project(":host:clipboard-sdl"))
    runtimeOnly(project(":host:text-input-sdl"))
    runtimeOnly(project(":host:file-dialog-sdl"))
    runtimeOnly(project(":host:opener-sdl"))
}

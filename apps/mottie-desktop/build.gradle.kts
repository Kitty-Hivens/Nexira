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

    // Who a person can sign in with.
    runtimeOnly(project(":engine:client-auth-smartycraft"))
    runtimeOnly(project(":engine:client-auth-microsoft"))

    // Who it is, and where its files are, which is Nexira's folder for now: the skins and the accounts are the same ones.
    runtimeOnly(project(":modules:mottie-information"))
    runtimeOnly(project(":modules:app-files"))
    runtimeOnly(project(":modules:diagnostics"))
    // The application asks the local network nothing, see the library.
    runtimeOnly(project(":artifacts:no-local-network"))
    // What it ships from others and the licenses' texts.
    runtimeOnly(project(":modules:app-notices"))

    runtimeOnly(project(":host:platform-sdl"))
    runtimeOnly(project(":host:window-sdl"))
    runtimeOnly(project(":host:draw-target-gl"))
    runtimeOnly(project(":host:draw-target-software"))
    runtimeOnly(project(":host:cursor-sdl"))
    runtimeOnly(project(":host:clipboard-sdl"))
    runtimeOnly(project(":host:text-input-sdl"))
    runtimeOnly(project(":host:file-dialog-sdl"))
    runtimeOnly(project(":host:opener-sdl"))
    runtimeOnly(project(":host:main-dispatcher"))
    // Reading pictures: the skins the wardrobe tells apart, and the mod icons the content scan bounds.
    runtimeOnly(project(":modules:raster-skia"))
    // The records of installed packs, found by the packs API on the class path.
    runtimeOnly(project(":modules:pack-store-xodus"))
}

// For a run from source: an installed launcher brings its entry with it, and without one a panel that draws by entries
// has nothing to draw. Asked for by hand, since it writes into the person's own menu.
tasks.register<Copy>("installEntry") {
    group = "distribution"
    description = "Puts Mottie and its icon into this person's application menu, started from this source tree."
    val gradlew = rootProject.file("gradlew").path
    from("mottie.desktop") {
        into("applications")
        filter { it.replace("@EXEC@", "\"$gradlew\" -p \"${gradlew.substringBeforeLast('/')}\" :apps:mottie-desktop:run") }
    }
    from(rootProject.file("modules/mottie/mottie.svg")) { into("icons/hicolor/scalable/apps") }
    into(providers.environmentVariable("XDG_DATA_HOME").orElse(providers.systemProperty("user.home").map { "$it/.local/share" }))
    doNotTrackState("The folder is the person's own and holds far more than this puts there")
}

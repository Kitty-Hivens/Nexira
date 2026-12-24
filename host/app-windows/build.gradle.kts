plugins {
    id("nexira.module")
    alias(libs.plugins.kotlin.jvm)
}

// An application made of windows, running on the host.
//
// NOT a provider and NOT a contract: it answers no question a windowing system answers differently, and there is no
// second way to do this given the four contracts it stands on. It is the piece that was missing between them: a
// toolkit runs ONE interface in ONE window, and an application is several windows that open and close while one pump
// turns, with a crash in one of them not taking the rest down. Every consumer wrote that loop again by hand, which is
// exactly the kind of thing a third artifact both depend on exists for.
//
// It names contracts only, never a provider, which the root build holds it to. An assembly picks who answers them.
dependencies {
    api(project(":host:platform-api"))
    api(project(":host:window-api"))
    api(project(":host:draw-target-api"))
    api(project(":host:toolkit-api"))
    // Taken where an assembly brought one and done without where it did not, which is what `uses` means in the
    // manifest: an interface nobody types in wants no input method.
    api(project(":host:text-input-api"))
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.slf4j.api)
    // Named only because the drawing contract names Skia in its own signature, which it does for the reason its
    // header gives. compileOnly for the reason that contract is: the copy that runs is Compose's.
    compileOnly(libs.skiko.awt)

    testImplementation(kotlin("test"))
    testImplementation(libs.kotlinx.coroutines.test)
    // A target answered by hand has to name the canvas it would hand out, although nothing here draws into one.
    testImplementation(libs.skiko.awt)
}

kotlin {
    jvmToolchain(25)
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

// What this module says about itself, written into its artifact so a loader that never saw this
// project can read what it answers to and what it needs. See nexira.module.
// The contracts it is compiled against AND the providers it needs to run: the first is what makes it build, the
// second is what makes it do anything, and a module that named only the first would load into an assembly with
// nothing to open a window with.
module {
    id = "nexira.app.windows"
    provides("nexira.app.windows" to "1.1")
    requires(
        "nexira.platform.api" to "1.0",
        "nexira.window.api" to "2.0",
        "nexira.draw.api" to "1.0",
        "nexira.toolkit.api" to "1.1",
        "nexira.platform" to "1.0",
        "nexira.window" to "1.0",
        "nexira.draw" to "1.0",
        "nexira.toolkit" to "1.0",
    )
    uses("nexira.textinput.api" to "1.0", "nexira.textinput" to "1.0")
}

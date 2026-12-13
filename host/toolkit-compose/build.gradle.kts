plugins {
    id("nexira.module")
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.compose.compiler)
}

// Compose answering the toolkit contract.
//
// Two files: the tables that put the platform's vocabulary into Compose's words, and the one file that reaches into
// Compose's internals. The second is the reason this module is small on purpose, see its header.
dependencies {
    api(project(":host:toolkit-api"))
    // The pointer's shape is asked of this, and it is named in the constructor, so it travels with the artifact.
    api(project(":host:cursor-api"))
    // The shapes as Compose's own pointer type, which is what an interface written in Compose hands over. Not a
    // provider and not a contract: the table has to live somewhere both this and the look's cursor axis can read.
    implementation(project(":host:cursor-compose"))
    api(project(":host:clipboard-api"))
    implementation(libs.compose.runtime)
    implementation(libs.compose.ui)
    implementation(libs.slf4j.api)

    testImplementation(kotlin("test"))
    testImplementation(libs.compose.foundation)
    // Only a test draws without a launcher round it, so only a test has to bring Skia's own natives. In a launcher
    // the copy that runs is Compose's, see the catalog.
    testRuntimeOnly(libs.skiko.awt.runtime)
    // The live probe needs the real stack under it: a pump, a window and a GL context. Allowed in a test
    // configuration alone, because a toolkit is only honestly checked against a window a compositor gave.
    testImplementation(project(":host:platform-sdl"))
    testImplementation(project(":host:window-sdl"))
    testImplementation(project(":host:draw-target-gl"))
    // The probe closes the loop this contract opens: what the toolkit says about the caret is what the windowing
    // system is told. Neither module names the other, so the check that they fit has to stand outside both.
    testImplementation(project(":host:text-input-sdl"))
}

kotlin {
    jvmToolchain(27)
    compilerOptions {
        // The internals this module exists to keep in one place. Named here rather than per file so the opt-in is
        // visible in the build, which is where somebody looks when asking what a Compose bump can break.
        optIn.add("androidx.compose.ui.InternalComposeUiApi")
        optIn.add("androidx.compose.ui.ExperimentalComposeUiApi")
    }
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    // Nothing here opens an AWT window. The typed-character path makes an AWT event out of a Canvas that is never
    // shown, which works headless, and a test that ran otherwise would be testing a different path than a launcher.
    systemProperty("java.awt.headless", "true")
}

// What this module says about itself, written into its artifact so a loader that never saw this
// project can read what it answers to and what it needs. See nexira.module.
module {
    id = "nexira.toolkit.compose"
    provides("nexira.toolkit" to "1.0")
    requires("nexira.toolkit.api" to "1.0")
    // The pointer's shape, where the assembly brought something that draws one. Used and not required: an interface
    // with no cursor still opens, and the desktop goes on drawing whatever it was drawing.
    uses("nexira.cursor.api" to "1.0")
}

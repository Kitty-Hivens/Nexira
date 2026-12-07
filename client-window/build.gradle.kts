plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

// What the launcher asks of a window beyond what the window contract answers: where its own frame is, how it opens,
// and how it was left. It stands on the CONTRACT and names no provider, so an assembly decides what opens the window.
//
// Most of this module used to be the other half of that contract, written against AWT: the X11 window manager's
// properties, the Win32 frame, the frame's extended state, and a move and a resize carried out by hand. The window
// contract answers all of it now, and the window manager carries the move and the resize itself.
dependencies {
    implementation(project(":transfers"))
    implementation(project(":files"))
    api(project(":window-api"))
    api(project(":platform-api"))
    // Which OS this is, and the atomic file write the window record is saved with.
    implementation(project(":machine"))
    // The window's state is published as StateFlows, so callers see the type.
    api(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.slf4j.api)

    testImplementation(kotlin("test"))
}

tasks.test {
    useJUnitPlatform()
}

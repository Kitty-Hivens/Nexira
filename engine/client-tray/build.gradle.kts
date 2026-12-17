plugins {
    alias(libs.plugins.kotlin.jvm)
}

dependencies {
    // The tray's only real dependency: libtray renders the native icon + menu
    // (DBusMenu / Shell_NotifyIcon / NSMenu). No client-core, no launch engine,
    // no auth -- the tray is a window-and-status surface, so the menu can never
    // reach the launch pipeline. That boundary is the whole point of the seam.
    implementation(libs.libtray)
    // Whether the desktop shows the icon is a state, and it changes while the launcher runs.
    api(libs.kotlinx.coroutines.core)
    implementation(libs.slf4j.api)

    testImplementation(kotlin("test"))
    testImplementation(libs.kotlinx.coroutines.test)
}

tasks.test {
    useJUnitPlatform()
}

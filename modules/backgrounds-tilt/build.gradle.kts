plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose.compiler)
}

// The tilt of a phone as what moves the wallpaper. Android only, since the sensor is its.
android { namespace = "dev.hivens.backgrounds.tilt" }

dependencies {
    api(project(":modules:background-api"))
    api(project(":kernel:module-api"))
    implementation(libs.compose.runtime)
    implementation(libs.compose.ui)
}

plugins {
    alias(libs.plugins.android.library)
}

// Answers the file picker API on a phone, with the system's own picker. Android only, since the picker exists nowhere else.
android { namespace = "dev.hivens.filepicker.android" }

dependencies {
    api(project(":modules:file-picker-api"))
    api(project(":kernel:module-api"))
    implementation(libs.filekit.core)
    implementation(libs.filekit.dialogs.compose)
    implementation(libs.slf4j.api)
}

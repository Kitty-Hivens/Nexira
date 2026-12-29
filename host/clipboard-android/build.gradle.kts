plugins {
    alias(libs.plugins.android.library)
}

// Answers the clipboard contract on a phone.
android { namespace = "dev.hivens.clipboard.android" }

dependencies {
    api(project(":host:clipboard-api"))
    implementation(project(":host:android-context"))
}

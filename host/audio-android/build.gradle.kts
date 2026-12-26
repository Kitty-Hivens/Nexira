plugins {
    alias(libs.plugins.android.library)
}

// Answers the audio contract on a phone, over AudioTrack.
android { namespace = "dev.hivens.audio.android" }

dependencies {
    api(project(":host:audio-api"))
    implementation(project(":kernel:module-api"))
}

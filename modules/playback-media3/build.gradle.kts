plugins {
    alias(libs.plugins.android.library)
}

// Answers the playback API on a phone, with Media3 over the system's decoders and its audio focus.
android { namespace = "dev.hivens.playback.media3" }

dependencies {
    api(project(":modules:playback-api"))
    api(project(":kernel:module-api"))
    implementation(project(":host:android-context"))
    implementation(libs.media3.exoplayer)
    implementation(libs.slf4j.api)
}

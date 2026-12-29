plugins {
    alias(libs.plugins.android.library)
}

// Answers the opener contract on a phone, with an intent the system finds an application for.
android { namespace = "dev.hivens.opener.android" }

dependencies {
    api(project(":host:opener-api"))
    implementation(project(":host:android-context"))
    implementation(libs.slf4j.api)
}

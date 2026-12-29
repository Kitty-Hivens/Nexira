plugins {
    alias(libs.plugins.android.library)
}

// The application's context on a phone, for a provider found on the class path, which is handed nothing as it is made.
// No provider itself: the phone's providers each depend on it, and it knows none of them.
android { namespace = "dev.hivens.android.context" }

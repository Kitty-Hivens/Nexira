plugins {
    alias(libs.plugins.android.library)
}

// The Android graphics library answering the raster codec contract on a phone: encoded bytes in, straight RGBA or
// PNG out. Android only, since BitmapFactory exists nowhere else. It finds its way to callers the same way as the
// desktop codec, as a service of the contract in META-INF/services.
android { namespace = "dev.hivens.raster.android" }

dependencies {
    api(project(":modules:raster-api"))
}

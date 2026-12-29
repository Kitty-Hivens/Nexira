# raster-android

The raster codec on Android: the Android graphics library (`BitmapFactory`) answering [`raster-api`](../raster-api/README.md).

## Using it

Nothing names it. Put it on the Android class path and `Rasters.found` answers with it:

```kotlin
getByName("androidMain") {
    dependencies {
        runtimeOnly(project(":modules:raster-android"))
    }
}
```

## What to know

- **Android only.** `BitmapFactory` exists nowhere else, so the module has no JVM target.
- **The header is read first** (`inJustDecodeBounds`), so a picture over the limits allocates nothing.
- **The pixels come back with straight alpha.** Android keeps a bitmap premultiplied, and `getPixels` answers straight ARGB.
- **Not yet run on a device.** It compiles and is packaged with its service entry. The first run on a phone is still to be done.

# raster-skia

The desktop raster codec: Skia answering [`raster-api`](../raster-api/README.md). It reads PNG, JPEG, GIF and WebP into pixels and writes PNG, without java.desktop.

## Using it

Nothing names it. Put it on the class path and `Rasters.found` answers with it:

```kotlin
dependencies {
    implementation(project(":modules:raster-api"))
    runtimeOnly(project(":modules:raster-skia"))
}
```

## What to know

- **The Skia that runs is Compose's.** Skia is `compileOnly` here, so the codec uses the copy Compose brings. A process without Compose (a test, a tool) brings `skiko-awt` and `skiko-awt-runtime-all` itself.
- **Scaling is linear filtering** into a premultiplied surface, read back as straight alpha. A half-transparent colour comes back within two units per channel.
- **An animated picture gives its first frame.**

## What it provides

`nexira.raster` 1.0, requiring `nexira.raster.api` 1.0.

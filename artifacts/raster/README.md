# raster

A picture as its pixels, for code that reads them and draws nothing. It names no toolkit, so reading a pixel does not bring Compose in.

## Using it

```kotlin
dependencies {
    implementation(project(":artifacts:raster"))
}
```

```kotlin
val picture = decodeRaster(file.readBytes()) ?: return "this is no picture"
val transparent = picture.alphaAt(x = 0, y = 0) == 0
```

`decodeRaster` reads PNG, JPEG and whatever else the platform does, and answers null for bytes that are no picture. `argb` holds the pixels row by row from the top left, with the colour not multiplied by the alpha.

## What to know

- **A fully transparent pixel is always `0`.** The colour a file carries under it is dropped, so the same picture saved by two programs compares equal.
- **The whole picture is in memory**, four bytes a pixel. It is meant for skins and icons rather than photographs.
- To show a picture use [`pictures`](../pictures) and the kit, not this.

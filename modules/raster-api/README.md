# raster-api

The raster image codec contract: read an encoded picture (PNG, JPEG, GIF, WebP) into pixels, and write pixels as PNG. Bytes in, pixels or bytes out. No codec's own type crosses it.

## Using it

```kotlin
dependencies {
    implementation(project(":modules:raster-api"))
}
```

```kotlin
val codec = Rasters.found ?: return null              // null: the assembly carries no codec
val size = codec.measure(bytes) ?: return null         // from the header, no decoding
val raster = codec.decode(bytes, maxEdge = 128) ?: return null
val png: ByteArray? = codec.encodePng(raster)
val argb: IntArray = raster.toArgb()                   // one Int per pixel, for a window icon
```

| Member                             | What it does                                                                                      |
|------------------------------------|---------------------------------------------------------------------------------------------------|
| `Rasters.found`                    | The codec on the class path, or null where the assembly brought none.                             |
| `measure(encoded)`                 | The width and height the header declares, without decoding the pixels.                            |
| `decode(encoded, maxEdge, limits)` | The pixels, scaled down to fit `maxEdge` with the ratio kept. Null over `limits` or on bad bytes. |
| `encodePng(raster)`                | The raster as PNG bytes.                                                                          |
| `isAnimated(encoded)`              | Whether there is more than one frame.                                                             |
| `scaled(raster, size)`             | The raster at another size, or null from a codec that does not scale.                             |
| `Raster`                           | Width, height and RGBA8888 bytes, straight (not premultiplied) alpha.                             |
| `RasterLimits`                     | `maxPixels` (4096 by 4096) and `maxSourceBytes` (32 MiB) an untrusted picture is held to.         |
| `toArgb()`, `RasterSize.fitInto()` | The pixels as ARGB ints, and the size that fits a square bound.                                   |
| `alphaAt(x, y)`                    | The alpha of one pixel, 0 to 255.                                                                 |
| `isFlat()`                         | Whether the picture is about one colour, as a frame of black is.                                  |

## What to know

- **Nothing throws on bad input.** A picture from a mod archive or a download is untrusted, so the answer to bytes that do not decode is null.
- **The size is checked before decoding.** A small file can declare a raster of hundreds of millions of pixels. `decode` reads the header first and refuses a picture over `limits.maxPixels`.
- **The alpha is straight.** Hand the pixels to anything that expects premultiplied alpha and every semi-transparent pixel darkens.
- **A picture is only scaled down.** `maxEdge` of zero or less means its own size.
- **No thread is assumed.** Each call is pure work over bytes. Keep anything larger than an icon off the thread that draws.

## What answers it

[`raster-skia`](../raster-skia/README.md) on the desktop and [`raster-android`](../raster-android/README.md) on a phone. A module outside this tree names the API in its manifest as `nexira.raster.api=1.1`.

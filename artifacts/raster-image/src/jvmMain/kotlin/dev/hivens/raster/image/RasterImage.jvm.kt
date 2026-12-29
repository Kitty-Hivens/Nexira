// One name on both platforms, since a plain jar compiled against one runs on the other.
@file:JvmName("RasterImages")

package dev.hivens.raster.image

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import dev.hivens.raster.api.Raster
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo

/** An image and not a bitmap, which Skia would upload to the GPU again at every frame that draws it. */
actual fun Raster.toImageBitmap(): ImageBitmap =
    Image.makeRaster(ImageInfo(width, height, ColorType.RGBA_8888, ColorAlphaType.UNPREMUL), pixels, width * 4)
        .toComposeImageBitmap()

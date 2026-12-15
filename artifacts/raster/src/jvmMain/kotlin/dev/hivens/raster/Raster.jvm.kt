package dev.hivens.raster

import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import java.nio.ByteBuffer
import java.nio.ByteOrder

actual fun decodeRaster(bytes: ByteArray): Raster? = runCatching {
    Image.makeFromEncoded(bytes).use { image ->
        Bitmap().use { bitmap ->
            // Through pixels multiplied by their alpha, the way a toolkit holds a picture, so that what a fully
            // transparent pixel had for a colour is forgotten here as it is there. A picture told apart by its pixels
            // is told apart the same by everybody.
            bitmap.allocPixels(ImageInfo(image.width, image.height, ColorType.BGRA_8888, ColorAlphaType.PREMUL))
            check(image.readPixels(bitmap))
            val straight = ImageInfo(image.width, image.height, ColorType.BGRA_8888, ColorAlphaType.UNPREMUL)
            val raw = checkNotNull(bitmap.readPixels(straight, image.width * 4))
            val argb = IntArray(image.width * image.height)
            ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN).asIntBuffer().get(argb)
            Raster(image.width, image.height, argb)
        }
    }
}.getOrNull()

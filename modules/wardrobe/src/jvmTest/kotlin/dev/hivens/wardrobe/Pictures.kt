package dev.hivens.wardrobe

import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.IRect
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo

/** A picture in one colour, and with [narrow] the fourth column of the right arm left out as a skin for narrow arms leaves it. */
internal fun png(colour: Int, width: Int = 64, height: Int = 64, narrow: Boolean = false, format: EncodedImageFormat = EncodedImageFormat.PNG): ByteArray =
    Bitmap().use { bitmap ->
        bitmap.allocPixels(ImageInfo.makeS32(width, height, ColorAlphaType.PREMUL))
        bitmap.erase(colour)
        if (narrow) bitmap.erase(0, IRect.makeXYWH(54, 20, 2, 12))
        Image.makeFromBitmap(bitmap).use { image -> image.encodeToData(format)!!.use { it.bytes } }
    }

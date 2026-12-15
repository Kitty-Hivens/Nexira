package dev.hivens.raster

import android.graphics.BitmapFactory

actual fun decodeRaster(bytes: ByteArray): Raster? {
    val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
    val argb = IntArray(bitmap.width * bitmap.height)
    bitmap.getPixels(argb, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
    return Raster(bitmap.width, bitmap.height, argb)
}

package dev.hivens.raster

/** A picture as its pixels: [argb] row by row from the top left, the colour not multiplied by the alpha. */
class Raster(val width: Int, val height: Int, val argb: IntArray) {
    /** The alpha of the pixel at [x] and [y], 0 to 255. */
    fun alphaAt(x: Int, y: Int): Int = argb[y * width + x] ushr 24
}

/** Reads an encoded picture (PNG, JPEG and what else the platform reads), or answers null where [bytes] are not one. */
expect fun decodeRaster(bytes: ByteArray): Raster?

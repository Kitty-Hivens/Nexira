package dev.hivens.raster.android

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import dev.hivens.raster.api.Raster
import dev.hivens.raster.api.RasterLimits
import dev.hivens.raster.api.RasterSize
import dev.hivens.raster.api.Rasters
import dev.hivens.raster.api.fitInto
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer

/**
 * The raster codec on Android, through [BitmapFactory].
 *
 * The size check decodes the header only (`inJustDecodeBounds`), so a picture over the limits is refused before
 * any pixel is allocated. Android keeps a bitmap premultiplied, and `getPixels` answers straight ARGB, which is
 * the alpha the contract promises.
 */
class AndroidRasters : Rasters {

    override fun measure(encoded: ByteArray): RasterSize? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(encoded, 0, encoded.size, bounds)
        return RasterSize(bounds.outWidth, bounds.outHeight).takeIf { it.width > 0 && it.height > 0 }
    }

    override fun decode(encoded: ByteArray, maxEdge: Int, limits: RasterLimits): Raster? {
        if (encoded.size.toLong() > limits.maxSourceBytes) return null
        val declared = measure(encoded) ?: return null
        if (declared.pixels > limits.maxPixels) return null
        return runCatching {
            val decoded = BitmapFactory.decodeByteArray(encoded, 0, encoded.size) ?: return null
            val target = RasterSize(decoded.width, decoded.height).fitInto(maxEdge)
            val bitmap = if (target.width == decoded.width && target.height == decoded.height) decoded
            else Bitmap.createScaledBitmap(decoded, target.width, target.height, true)
            val argb = bitmap.copy(Bitmap.Config.ARGB_8888, false)
            straightRgba(argb)
        }.onFailure { Log.d(TAG, "A picture could not be decoded", it) }.getOrNull()
    }

    override fun encodePng(raster: Raster): ByteArray? = runCatching {
        // Android takes pixels as straight ARGB ints in setPixels, so the RGBA bytes are packed into that.
        val bitmap = Bitmap.createBitmap(raster.width, raster.height, Bitmap.Config.ARGB_8888)
        val argb = IntArray(raster.width * raster.height) { i ->
            val o = i * 4
            ((raster.pixels[o + 3].toInt() and 0xFF) shl 24) or ((raster.pixels[o].toInt() and 0xFF) shl 16) or
                ((raster.pixels[o + 1].toInt() and 0xFF) shl 8) or (raster.pixels[o + 2].toInt() and 0xFF)
        }
        bitmap.setPixels(argb, 0, raster.width, 0, 0, raster.width, raster.height)
        val out = ByteArrayOutputStream()
        if (bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) out.toByteArray() else null
    }.onFailure { Log.d(TAG, "A raster could not be encoded as PNG", it) }.getOrNull()

    /**
     * [bitmap]'s pixels as straight RGBA bytes. `getPixels` already answers straight (unpremultiplied) ARGB ints,
     * so this only reorders the channels.
     */
    private fun straightRgba(bitmap: Bitmap): Raster {
        val w = bitmap.width
        val h = bitmap.height
        val argb = IntArray(w * h)
        bitmap.getPixels(argb, 0, w, 0, 0, w, h)
        val out = ByteBuffer.allocate(w * h * 4)
        for (p in argb) {
            out.put((p shr 16).toByte()).put((p shr 8).toByte()).put(p.toByte()).put((p ushr 24).toByte())
        }
        return Raster(w, h, out.array())
    }

    private companion object {
        const val TAG = "AndroidRasters"
    }
}

package dev.hivens.raster.android

import android.graphics.Bitmap
import android.graphics.ColorSpace
import android.graphics.ImageDecoder
import android.util.Log
import dev.hivens.raster.api.Raster
import dev.hivens.raster.api.RasterLimits
import dev.hivens.raster.api.RasterSize
import dev.hivens.raster.api.Rasters
import dev.hivens.raster.api.fitInto
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer

/**
 * The raster codec on Android, through [ImageDecoder], which scales a picture down while it reads it and turns a photo the
 * way it was taken.
 *
 * The size check reads the header only, so a picture over the limits is refused before
 * any pixel is allocated. Android keeps a bitmap premultiplied, and `getPixels` answers straight ARGB, which is
 * the alpha the contract promises.
 */
class AndroidRasters : Rasters {

    override fun measure(encoded: ByteArray): RasterSize? = header(encoded)?.size?.takeIf { it.width > 0 && it.height > 0 }

    override fun decode(encoded: ByteArray, maxEdge: Int, limits: RasterLimits): Raster? {
        if (encoded.size.toLong() > limits.maxSourceBytes) return null
        val declared = measure(encoded) ?: return null
        if (declared.pixels > limits.maxPixels) return null
        return runCatching {
            val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(encoded))) { decoder, info, _ ->
                // Software pixels, since they are read back, which a hardware bitmap refuses.
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB))
                val own = RasterSize(info.size.width, info.size.height)
                val target = own.fitInto(maxEdge)
                if (target != own) decoder.setTargetSize(target.width, target.height)
            }
            straightRgba(bitmap)
        }.onFailure { Log.d(TAG, "A picture could not be decoded", it) }.getOrNull()
    }

    override fun isAnimated(encoded: ByteArray): Boolean = header(encoded)?.animated ?: false

    private class Header(val size: RasterSize, val animated: Boolean)

    /** What the header says, which the decoder hands over just before it would decode. A photo's sides are already turned. */
    private fun header(encoded: ByteArray): Header? {
        var header: Header? = null
        val _ = runCatching {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(encoded))) { _, info, _ ->
                header = Header(RasterSize(info.size.width, info.size.height), info.isAnimated)
                throw HeaderRead()
            }
        }
        return header
    }

    override fun scaled(raster: Raster, size: RasterSize): Raster? {
        if (raster.size == size) return raster
        return runCatching { straightRgba(Bitmap.createScaledBitmap(bitmapOf(raster), size.width, size.height, true)) }
            .onFailure { Log.d(TAG, "A raster could not be scaled", it) }
            .getOrNull()
    }

    override fun encodePng(raster: Raster): ByteArray? = runCatching {
        val out = ByteArrayOutputStream()
        if (bitmapOf(raster).compress(Bitmap.CompressFormat.PNG, 100, out)) out.toByteArray() else null
    }.onFailure { Log.d(TAG, "A raster could not be encoded as PNG", it) }.getOrNull()

    private fun bitmapOf(raster: Raster): Bitmap {
        // Android takes pixels as straight ARGB ints in setPixels, so the RGBA bytes are packed into that.
        val bitmap = Bitmap.createBitmap(raster.width, raster.height, Bitmap.Config.ARGB_8888)
        val argb = IntArray(raster.width * raster.height) { i ->
            val o = i * 4
            ((raster.pixels[o + 3].toInt() and 0xFF) shl 24) or ((raster.pixels[o].toInt() and 0xFF) shl 16) or
                ((raster.pixels[o + 1].toInt() and 0xFF) shl 8) or (raster.pixels[o + 2].toInt() and 0xFF)
        }
        bitmap.setPixels(argb, 0, raster.width, 0, 0, raster.width, raster.height)
        return bitmap
    }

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

    private class HeaderRead : RuntimeException()

    private companion object {
        const val TAG = "AndroidRasters"
    }
}

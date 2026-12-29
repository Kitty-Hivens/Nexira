package dev.hivens.raster.skia

import dev.hivens.raster.api.Raster
import dev.hivens.raster.api.RasterLimits
import dev.hivens.raster.api.RasterSize
import dev.hivens.raster.api.Rasters
import dev.hivens.raster.api.fitInto
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Codec
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Data
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface
import org.slf4j.LoggerFactory

/**
 * The raster codec on the desktop, through Skia.
 *
 * Skia is already in the process for drawing the interface, so decoding and scaling through it costs no library
 * of its own, and none of it loads java.desktop's native image code.
 *
 * The size check reads only the header ([Codec] parses it without decoding pixels). A picture is decoded at its
 * own size and then drawn into a smaller surface with linear filtering where it has to fit a bound, which is the
 * same filtering the desktop icon scaling used before.
 */
class SkiaRasters : Rasters {

    private val log = LoggerFactory.getLogger(SkiaRasters::class.java)

    override fun measure(encoded: ByteArray): RasterSize? = runCatching {
        Data.makeFromBytes(encoded).use { data ->
            Codec.makeFromData(data).use { codec ->
                if (codec.encodedOrigin.swapsWidthHeight()) RasterSize(codec.height, codec.width) else RasterSize(codec.width, codec.height)
            }
        }
    }.getOrNull()?.takeIf { it.width > 0 && it.height > 0 }

    override fun decode(encoded: ByteArray, maxEdge: Int, limits: RasterLimits): Raster? {
        if (encoded.size.toLong() > limits.maxSourceBytes) return null
        val declared = measure(encoded) ?: return null
        if (declared.pixels > limits.maxPixels) {
            log.debug("A picture declaring {}x{} is over the limit of {} pixels and is not decoded", declared.width, declared.height, limits.maxPixels)
            return null
        }
        return runCatching {
            Image.makeFromEncoded(encoded).use { image ->
                val target = RasterSize(image.width, image.height).fitInto(maxEdge)
                if (target.width == image.width && target.height == image.height) read(image) else scaled(image, target)
            }
        }.onFailure { log.debug("A picture could not be decoded", it) }.getOrNull()
    }

    override fun isAnimated(encoded: ByteArray): Boolean = runCatching {
        Data.makeFromBytes(encoded).use { data -> Codec.makeFromData(data).use { codec -> codec.frameCount > 1 } }
    }.getOrDefault(false)

    override fun scaled(raster: Raster, size: RasterSize): Raster? {
        if (raster.size == size) return raster
        return runCatching { image(raster).use { scaled(it, size) } }.onFailure { log.debug("A raster could not be scaled", it) }.getOrNull()
    }

    override fun encodePng(raster: Raster): ByteArray? = runCatching {
        image(raster).use { image ->
            image.encodeToData(EncodedImageFormat.PNG)?.use { it.bytes }
        }
    }.onFailure { log.debug("A raster could not be encoded as PNG", it) }.getOrNull()

    private fun image(raster: Raster): Image = Image.makeRaster(straight(raster.width, raster.height), raster.pixels, raster.width * 4)

    /** [image]'s pixels at its own size, as straight RGBA. */
    private fun read(image: Image): Raster? = Bitmap().use { bitmap ->
        if (!bitmap.allocPixels(straight(image.width, image.height))) return null
        if (!image.readPixels(bitmap)) return null
        bitmap.toRaster()
    }

    /**
     * [image] drawn into [target] with linear filtering, read back as straight RGBA.
     *
     * The surface is premultiplied, because Skia draws only into premultiplied or opaque surfaces. The read into
     * a bitmap of straight alpha converts the pixels on the way out.
     */
    private fun scaled(image: Image, target: RasterSize): Raster? =
        Surface.makeRaster(ImageInfo(target.width, target.height, ColorType.RGBA_8888, ColorAlphaType.PREMUL)).use { surface ->
            surface.canvas.drawImageRect(
                image,
                Rect.makeWH(image.width.toFloat(), image.height.toFloat()),
                Rect.makeWH(target.width.toFloat(), target.height.toFloat()),
                FilterMipmap(FilterMode.LINEAR, MipmapMode.NONE),
                null,
                true,
            )
            Bitmap().use { bitmap ->
                if (!bitmap.allocPixels(straight(target.width, target.height))) return null
                if (!surface.readPixels(bitmap, 0, 0)) return null
                bitmap.toRaster()
            }
        }

    private fun straight(width: Int, height: Int) = ImageInfo(width, height, ColorType.RGBA_8888, ColorAlphaType.UNPREMUL)

    private fun Bitmap.toRaster(): Raster? {
        val info = imageInfo
        val pixels = readPixels(info, info.width * 4, 0, 0) ?: return null
        return Raster(info.width, info.height, pixels)
    }
}

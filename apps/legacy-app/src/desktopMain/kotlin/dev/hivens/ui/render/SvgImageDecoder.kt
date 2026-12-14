package dev.hivens.ui.render

import androidx.annotation.VisibleForTesting
import coil3.asImage
import coil3.ImageLoader
import coil3.decode.DecodeResult
import coil3.decode.Decoder
import coil3.decode.ImageSource
import coil3.fetch.SourceFetchResult
import coil3.request.Options
import dev.hivens.vector.api.VectorAsk
import dev.hivens.vector.api.VectorRaster
import dev.hivens.vector.api.Vectors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okio.BufferedSource
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.ImageInfo

/**
 * The picture loader's way in to whoever rasterises a vector document.
 *
 * All this does is recognise an SVG in a response and hand its bytes over. What the document looks like drawn,
 * what an untrusted one is held to and which library does the drawing are the vector contract's business, and
 * this names no renderer at all.
 *
 * It used to BE the renderer, and the shape of what it was is worth remembering: a Java2D rasteriser, a pass
 * over the markup with an HTML parser that rewrote every inlined document into a PNG because the renderer drew
 * an inlined SVG as a blank square, a data URI decoder, a percent decoder, a length parser and four budgets. A
 * renderer that handles nested documents itself took the lot out.
 */
internal class SvgImageDecoder(
    private val source: ImageSource,
    private val vectors: Vectors,
) : Decoder {

    override suspend fun decode(): DecodeResult? = withContext(Dispatchers.IO) {
        val limit = VectorAsk().limits.maxSourceBytes
        val bytes = source.source().use { s ->
            // One byte past the ceiling, so a document sitting exactly on it is still read whole and one over it
            // is recognised without the whole of it being pulled in first. The contract refuses the excess.
            s.request(limit + 1)
            s.readByteArray(minOf(s.buffer.size, limit + 1))
        }
        val raster = vectors.rasterise(bytes) ?: return@withContext null
        DecodeResult(image = raster.toSkiaBitmap().asImage(shareable = true), isSampled = false)
    }

    /**
     * Makes a decoder for an SVG response, and none at all where the assembly brought no renderer.
     *
     * Nothing is drawn rather than something wrong: with no decoder the loader falls through to its own, which
     * on this platform draws an SVG's shapes and none of its text, and a badge that is two blank colour blocks
     * is worse than a badge that did not load.
     */
    class Factory @JvmOverloads constructor(
        private val vectors: Vectors? = Vectors.found,
    ) : Decoder.Factory {
        override fun create(result: SourceFetchResult, options: Options, imageLoader: ImageLoader): Decoder? {
            val renderer = vectors ?: return null
            return if (isSvg(result)) SvgImageDecoder(result.source, renderer) else null
        }
    }

    internal companion object {

        /**
         * Whether this response is SVG.
         *
         * A declared image type is believed in both directions: a response that says it is a PNG is not read at
         * all. Anything vaguer than that (a plain file, a CDN answering `application/octet-stream`, no type at
         * all) has its head looked at.
         *
         * This runs for every image the app loads, not only for descriptions, so it must not be able to fail:
         * reading a fixed number of bytes demands that many exist, and a favicon or a one-pixel spacer is
         * shorter than that. It takes what is there.
         */
        @VisibleForTesting
        fun isSvg(result: SourceFetchResult): Boolean {
            val mime = result.mimeType
            if (mime != null && mime.startsWith("image/")) return mime.startsWith("image/svg")
            return looksLikeSvg(sniffHead(result.source.source()))
        }

        /** Up to [SNIFF_BYTES] from the front of [source], without consuming it and without demanding they exist. */
        @VisibleForTesting
        fun sniffHead(source: BufferedSource): ByteArray {
            val peek = source.peek()
            peek.request(SNIFF_BYTES)
            return peek.readByteArray(minOf(SNIFF_BYTES, peek.buffer.size))
        }

        private const val SNIFF_BYTES = 1024L

        /**
         * A root `<svg` within the head of the document. An XML prolog, a comment or a doctype may sit in front
         * of it, so the tag is looked for rather than expected first.
         */
        @VisibleForTesting
        fun looksLikeSvg(head: ByteArray): Boolean {
            val text = String(head, Charsets.UTF_8)
            return text.contains("<svg", ignoreCase = true)
        }
    }
}

/**
 * The rasterised document as a Skia bitmap, which is a copy of the bytes and nothing else.
 *
 * No channel swapping and no alpha arithmetic, because the contract hands over exactly what Skia takes: RGBA
 * in that byte order, premultiplied, rows with no padding. The old path converted an `INT_ARGB` raster pixel by
 * pixel in Kotlin, told Skia the reverse byte order and straight alpha, and a mistake in any of the three
 * showed up as a grey halo round every antialiased edge rather than as a failure.
 */
internal fun VectorRaster.toSkiaBitmap(): Bitmap {
    val bitmap = Bitmap()
    bitmap.allocPixels(ImageInfo(width, height, ColorType.RGBA_8888, ColorAlphaType.PREMUL))
    bitmap.installPixels(pixels)
    bitmap.setImmutable()
    return bitmap
}

package dev.hivens.vector.api

/**
 * What size a document is wanted at, and what it is held to while it is read.
 *
 * [width] and [height] are pixels, and zero means "as the document itself declares", which is the only honest
 * default: a vector has no size of its own until something states one, and inventing one puts the caller back
 * to guessing. Either one alone is allowed and the other follows the document's ratio.
 */
data class VectorAsk @JvmOverloads constructor(
    val width: Int = 0,
    val height: Int = 0,
    val limits: VectorLimits = VectorLimits.Default,
)

/**
 * What an untrusted document is held to. Both of these are the CALLER's side of the bargain, and what a
 * renderer guards itself is deliberately not here.
 *
 * Measured against resvg 0.51.0, which is why the list is this short. A two kilobyte document whose `use`
 * elements expand to half a billion shapes is refused by the renderer itself, in a tenth of a second, and a
 * `use` that names its own ancestor is reported as a loop and drawn as nothing. Ten levels of documents
 * inlined into one another, each claiming four thousand pixels a side, drew in under a second. So the counts,
 * the nesting depth and the pixel budget that used to stand here were guarding something that guards itself.
 *
 * What does NOT guard itself is the size: a document saying one hundred thousand pixels a side, drawn at the
 * size it asked for, took twenty seven seconds and produced nothing, and the same document drawn into a buffer
 * of [maxEdge] took under two tenths of a second. That is the whole reason this type exists.
 *
 * The constructor is overloaded per default rather than folded into one taking everything, so that a module
 * compiled against today's two limits goes on calling the constructor it was built against when a third
 * arrives. Kotlin otherwise turns an addition into a binary break, which this project has paid for twice.
 */
data class VectorLimits @JvmOverloads constructor(
    /**
     * The longest edge, in pixels, that a document may be drawn at. A document declaring more is drawn smaller,
     * keeping its ratio, rather than refused: a badge that asks for too much is still a badge.
     */
    val maxEdge: Int = 4096,
    /**
     * The most bytes a document may be. Checked by whoever reads them as well, since a check on the parsed
     * document is no help to a read that has already happened.
     */
    val maxSourceBytes: Long = 8L * 1024 * 1024,
) {
    companion object {
        /** What a description's pictures are held to, which is every caller so far. */
        val Default: VectorLimits = VectorLimits()
    }
}

/**
 * A rasterised document: [width] by [height] pixels in [pixels].
 *
 * The layout is RGBA8888, one byte per channel in that order, PREMULTIPLIED by the alpha, with rows one after
 * another and no padding, so a row is `width * 4` bytes and the whole is `width * height * 4`.
 *
 * Said in full because getting it wrong is silent and looks like a rendering fault: handing premultiplied data
 * to something expecting straight alpha darkens every antialiased edge, which is a soft grey halo round text
 * and nothing else wrong. It is premultiplied rather than straight because that is what a GPU samples and what
 * Skia takes without a conversion, so the common path costs no pass over the pixels.
 */
class VectorRaster(
    val width: Int,
    val height: Int,
    val pixels: ByteArray,
) {
    init {
        require(width > 0 && height > 0) { "a raster of ${width}x$height is nothing to draw" }
        require(pixels.size == width * height * 4) {
            "a ${width}x$height raster is ${width * height * 4} bytes of RGBA, not ${pixels.size}"
        }
    }
}

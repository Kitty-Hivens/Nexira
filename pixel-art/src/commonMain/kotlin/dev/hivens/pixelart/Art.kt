package dev.hivens.pixelart

import kotlin.math.roundToInt

/** An ARGB picture in art pixels that something is painted into, an island or a book, transparent where nothing is. */
class Art(val width: Int, val height: Int) : ArtCanvas {
    val px = IntArray(width * height)

    /** [c] over what is there at [alpha], a transparent pixel taking [c] at that alpha. */
    fun put(x: Int, y: Int, c: Int, alpha: Float = 1f) {
        if (x !in 0 until width || y !in 0 until height) return
        val a = alpha.coerceIn(0f, 1f)
        val under = px[y * width + x]
        px[y * width + x] = if (under ushr 24 == 0) (c and 0xFFFFFF) or ((a * 255).roundToInt() shl 24) else over(under, c or OPAQUE, a)
    }

    override fun plot(x: Int, y: Int, argb: Int) {
        if (x in 0 until width && y in 0 until height) px[y * width + x] = argb
    }

    override fun blend(x: Int, y: Int, argb: Int, alpha: Float) = put(x, y, argb, alpha)

    private fun over(x: Int, y: Int, t: Float): Int {
        fun ch(s: Int) = (((x shr s) and 0xFF) + (((y shr s) and 0xFF) - ((x shr s) and 0xFF)) * t).roundToInt()
        return OPAQUE or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }

    private companion object {
        const val OPAQUE = 0xFF shl 24
    }
}

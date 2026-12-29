package dev.hivens.video.skinema

import dev.hivens.raster.api.Raster
import dev.hivens.raster.api.RasterSize
import dev.hivens.raster.api.fitInto

/** How many pixels of a side are looked at for one of the small picture. More shows no better at this size. */
private const val LOOKS = 4

/** An RGBA picture made no larger than [edge] a side, each pixel the mean of a grid of [LOOKS] by [LOOKS] in its place. */
internal fun reduced(width: Int, height: Int, rgba: ByteArray, edge: Int): Raster {
    val to = RasterSize(width, height).fitInto(edge)
    val out = ByteArray(to.width * to.height * 4)
    for (y in 0 until to.height) {
        for (x in 0 until to.width) {
            val sum = IntArray(4)
            for (row in 0 until LOOKS) {
                val fromY = ((y + (row + 0.5) / LOOKS) * height / to.height).toInt()
                for (column in 0 until LOOKS) {
                    val at = (fromY * width + ((x + (column + 0.5) / LOOKS) * width / to.width).toInt()) * 4
                    for (c in 0..3) sum[c] += rgba[at + c].toInt() and 0xFF
                }
            }
            for (c in 0..3) out[(y * to.width + x) * 4 + c] = (sum[c] / (LOOKS * LOOKS)).toByte()
        }
    }
    return Raster(to.width, to.height, out)
}

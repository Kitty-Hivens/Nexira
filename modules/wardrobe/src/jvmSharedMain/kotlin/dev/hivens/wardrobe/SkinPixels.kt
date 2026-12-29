package dev.hivens.wardrobe

import dev.hivens.raster.api.Raster
import dev.hivens.raster.api.alphaAt
import java.security.MessageDigest

/**
 * Tells a picture by its pixels rather than by its file. A server encodes a skin anew on its way in and out, so the same
 * texture has different bytes at each hop and the same pixels at all of them. A fully transparent pixel counts as 0
 * whatever colour the file keeps under it, so the same picture saved by two programs has one fingerprint.
 */
internal fun Raster.fingerprint(): String {
    val digest = MessageDigest.getInstance("SHA-256")
    // A row at a time: the pixels of the largest skin are 64 MiB, and a second copy of them is not needed to hash them.
    val row = ByteArray(width * 4)
    for (y in 0 until height) {
        for (x in 0 until width) {
            val from = (y * width + x) * 4
            val to = x * 4
            val alpha = pixels[from + 3]
            val seen = alpha.toInt() != 0
            row[to] = alpha
            for (channel in 0..2) row[to + 1 + channel] = if (seen) pixels[from + channel] else 0
        }
        digest.update(row)
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
}

/** Whether this is laid out as a skin: 64 by 64, or 64 by 32 as it was before 1.8, or a multiple of either. */
internal val Raster.isSkin: Boolean get() = width >= 64 && width % 64 == 0 && (height == width || height * 2 == width)

/** Whether the skin leaves the fourth column of the right arm empty, which is what a skin for the narrow arms does. */
internal val Raster.isSlim: Boolean
    get() {
        if (!isSkin || height != width) return false
        val k = width / 64
        return (20..31).all { y -> alphaAt(54 * k, y * k) <= BARELY_THERE && alphaAt(55 * k, y * k) <= BARELY_THERE }
    }

private const val BARELY_THERE = 16

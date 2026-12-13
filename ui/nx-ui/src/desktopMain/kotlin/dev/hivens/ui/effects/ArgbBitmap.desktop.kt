package dev.hivens.ui.effects

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * The pixels as an immutable Skia image, which the GPU keeps as a texture. A bitmap would be uploaded again every time
 * the window redraws, and under a moving background that is every frame.
 */
internal actual fun bitmapOfArgb(pixels: IntArray, width: Int, height: Int): ImageBitmap {
    // N32 is BGRA in memory on little-endian machines, which is an ARGB int written low byte first.
    val bytes = ByteBuffer.allocate(pixels.size * 4).order(ByteOrder.LITTLE_ENDIAN)
    bytes.asIntBuffer().put(pixels)
    return Image.makeRaster(ImageInfo.makeN32(width, height, ColorAlphaType.UNPREMUL), bytes.array(), width * 4).toComposeImageBitmap()
}

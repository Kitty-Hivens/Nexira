package dev.hivens.ui.scene3d

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Each frame as an immutable Skia image: uploaded once when the frame is made, then kept on the GPU while it is shown,
 * however often the window around it redraws.
 */
internal actual fun ArgbImage(width: Int, height: Int): ArgbImage = object : ArgbImage {
    private val bytes = ByteBuffer.allocate(width * height * 4).order(ByteOrder.LITTLE_ENDIAN)
    private val info = ImageInfo.makeN32(width, height, ColorAlphaType.UNPREMUL)

    override fun toImageBitmap(pixels: IntArray): ImageBitmap {
        bytes.clear()
        bytes.asIntBuffer().put(pixels)
        // makeRaster copies the bytes, so the buffer is free for the next frame.
        return Image.makeRaster(info, bytes.array(), width * 4).toComposeImageBitmap()
    }
}

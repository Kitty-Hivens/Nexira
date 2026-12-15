package dev.hivens.ui.scene3d

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ImageInfo
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Each frame as an immutable Skia bitmap: uploaded once when the frame is made, then kept on the GPU while it is shown,
 * however often the window around it redraws.
 */
internal actual fun ArgbImage(width: Int, height: Int): ArgbImage = object : ArgbImage {
    private val bytes = ByteBuffer.allocate(width * height * 4).order(ByteOrder.LITTLE_ENDIAN)
    private val info = ImageInfo.makeN32(width, height, ColorAlphaType.UNPREMUL)

    override fun toImageBitmap(pixels: IntArray): ImageBitmap {
        bytes.clear()
        bytes.asIntBuffer().put(pixels)
        // installPixels copies the bytes, so the buffer is free for the next frame.
        val frame = Bitmap()
        frame.installPixels(info, bytes.array(), width * 4)
        return frame.setImmutable().asComposeImageBitmap()
    }

    // What was already recorded for the GPU holds the pixels by a count of its own, so closing takes nothing from a
    // picture on its way to the screen.
    override fun release(frame: ImageBitmap) = frame.asSkiaBitmap().close()
}

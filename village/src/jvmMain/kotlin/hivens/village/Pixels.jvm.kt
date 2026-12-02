package hivens.village

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * The pixels as an immutable Skia image. An image, unlike a bitmap, is turned into a texture once and kept on the GPU,
 * so drawing it every frame costs no upload.
 */
internal actual fun imageOf(px: IntArray, width: Int, height: Int): ImageBitmap {
    // N32 is BGRA in memory on the little-endian machines the desktop runs on, which is an ARGB int written low byte first.
    val bytes = ByteBuffer.allocate(px.size * 4).order(ByteOrder.LITTLE_ENDIAN)
    bytes.asIntBuffer().put(px)
    return Image.makeRaster(ImageInfo.makeN32(width, height, ColorAlphaType.UNPREMUL), bytes.array(), width * 4).toComposeImageBitmap()
}

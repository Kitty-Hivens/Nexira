package hivens.village

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import java.awt.image.BufferedImage

internal actual fun imageOf(px: IntArray, width: Int, height: Int): ImageBitmap =
    BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB).also { it.setRGB(0, 0, width, height, px, 0, width) }.toComposeImageBitmap()

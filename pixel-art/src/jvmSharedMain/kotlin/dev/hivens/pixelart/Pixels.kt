package dev.hivens.pixelart

import androidx.compose.ui.graphics.ImageBitmap

/** [px], ARGB and not premultiplied, [width] pixels to a row, as an image Compose draws and the GPU keeps. */
expect fun imageOf(px: IntArray, width: Int, height: Int): ImageBitmap

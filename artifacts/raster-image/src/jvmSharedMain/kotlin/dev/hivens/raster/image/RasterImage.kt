package dev.hivens.raster.image

import androidx.compose.ui.graphics.ImageBitmap
import dev.hivens.raster.api.Raster

/** The picture as an image to draw. The pixels are copied. */
expect fun Raster.toImageBitmap(): ImageBitmap

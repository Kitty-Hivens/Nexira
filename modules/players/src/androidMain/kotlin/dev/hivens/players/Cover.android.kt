package dev.hivens.players

import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import dev.hivens.raster.api.Raster
import dev.hivens.raster.api.toArgb

internal actual fun imageOf(raster: Raster): ImageBitmap =
    Bitmap.createBitmap(raster.toArgb(), raster.width, raster.height, Bitmap.Config.ARGB_8888).asImageBitmap()

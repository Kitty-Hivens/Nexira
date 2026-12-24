// One name on both platforms, since a plain jar compiled against one runs on the other.
@file:JvmName("RasterImages")

package dev.hivens.raster.image

import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import dev.hivens.raster.api.Raster
import dev.hivens.raster.api.toArgb

actual fun Raster.toImageBitmap(): ImageBitmap = Bitmap.createBitmap(toArgb(), width, height, Bitmap.Config.ARGB_8888).asImageBitmap()

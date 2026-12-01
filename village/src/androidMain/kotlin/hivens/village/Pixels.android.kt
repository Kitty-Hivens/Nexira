package hivens.village

import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap

internal actual fun imageOf(px: IntArray, width: Int, height: Int): ImageBitmap =
    Bitmap.createBitmap(px, width, height, Bitmap.Config.ARGB_8888).asImageBitmap()

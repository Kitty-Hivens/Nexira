package dev.hivens.players

import androidx.compose.ui.graphics.ImageBitmap
import dev.hivens.raster.api.Raster
import dev.hivens.raster.api.Rasters

/**
 * A cover for drawing, or null where it does not decode. Held to [COVER_EDGE], a full card on a dense display: covers come
 * several thousand pixels a side, tens of megabytes decoded.
 */
internal fun decodeCover(bytes: ByteArray): ImageBitmap? = Rasters.found?.decode(bytes, maxEdge = COVER_EDGE)?.let(::imageOf)

/** The pixels as the platform's bitmap. */
internal expect fun imageOf(raster: Raster): ImageBitmap

private const val COVER_EDGE = 512

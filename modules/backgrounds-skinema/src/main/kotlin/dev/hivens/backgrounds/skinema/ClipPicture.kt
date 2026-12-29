package dev.hivens.backgrounds.skinema

import dev.hivens.playback.api.Picture
import dev.hivens.raster.api.Raster
import dev.hivens.raster.api.Rasters
import dev.hivens.raster.api.fitInto
import dev.hivens.raster.api.isFlat
import dev.hivens.raster.api.turned

/** A card's cover and the desktop's own are no larger. */
private const val EDGE = 512

/**
 * A frame as the cover of its clip, turned the way it is seen by [turn] degrees, or null for a frame that says nothing: a clip
 * often begins on black, and the next one asked may show something.
 */
internal fun pictureOf(frame: Raster, turn: Int, codec: Rasters? = Rasters.found): Picture? {
    if (codec == null || frame.isFlat()) return null
    val small = codec.scaled(frame, frame.size.fitInto(EDGE)) ?: return null
    return codec.encodePng(small.turned(turn))?.let(::Picture)
}

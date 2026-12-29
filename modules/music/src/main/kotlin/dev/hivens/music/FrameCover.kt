package dev.hivens.music

import dev.hivens.playback.api.Picture
import dev.hivens.playback.api.PlaybackSource
import dev.hivens.raster.api.Rasters
import dev.hivens.raster.api.isFlat
import dev.hivens.video.api.VideoEngine
import java.nio.file.Path

/** A card's cover and the desktop's own are no larger. */
private const val EDGE = 512

/** Where a frame is looked for, in shares of the length: a video often begins on black, and may have more of it. */
private val LOOKED_AT = listOf(0.1, 0.3, 0.5, 0.7)

/**
 * A frame of [file] as its cover, for a video that carries none, or null for a file with no picture and in a build that
 * shows no video.
 */
internal suspend fun frameCover(file: Path, durationMs: Long, engine: VideoEngine? = VideoEngine.found, codec: Rasters? = Rasters.found): Picture? {
    if (engine == null || codec == null) return null
    return engine.stills(PlaybackSource.File(file)).use { stills ->
        for (share in LOOKED_AT) {
            val frame = stills.at((durationMs * share).toLong(), EDGE) ?: return@use null
            if (!frame.isFlat()) return@use codec.encodePng(frame)?.let(::Picture)
        }
        null
    }
}

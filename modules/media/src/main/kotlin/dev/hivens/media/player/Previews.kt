package dev.hivens.media.player

import androidx.compose.ui.graphics.ImageBitmap
import dev.hivens.raster.image.toImageBitmap
import dev.hivens.video.api.VideoStills
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Pictures of a video along its timeline. A hundred or so steps of it are asked for and the latest kept, so a pointer going
 * back and forth asks for nothing twice.
 */
internal class Previews(private val stills: VideoStills) : AutoCloseable {
    private val kept = object : LinkedHashMap<Long, ImageBitmap>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: Map.Entry<Long, ImageBitmap>): Boolean = size > KEPT
    }

    /** The step [positionMs] of a video of [durationMs] falls on, which is what a picture is asked for by. */
    fun stepOf(positionMs: Long, durationMs: Long): Long {
        val step = maxOf(SHORTEST_STEP_MS, durationMs / STEPS)
        return positionMs / step * step
    }

    /** The picture of the step at [stepMs] where it is there already. */
    @Synchronized
    fun known(stepMs: Long): ImageBitmap? = kept[stepMs]

    suspend fun at(stepMs: Long): ImageBitmap? = known(stepMs) ?: withContext(Dispatchers.Default) {
        stills.at(stepMs, EDGE)?.toImageBitmap()?.also { synchronized(this@Previews) { kept[stepMs] = it } }
    }

    override fun close() = stills.close()

    private companion object {
        const val STEPS = 150
        const val SHORTEST_STEP_MS = 1_000L
        const val KEPT = 60

        /** Twice what it is shown at, for a screen of scale 2. */
        const val EDGE = 352
    }
}

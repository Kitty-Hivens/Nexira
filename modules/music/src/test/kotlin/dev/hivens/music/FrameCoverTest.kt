package dev.hivens.music

import dev.hivens.playback.api.PlaybackSource
import dev.hivens.playback.api.PlaybackWant
import dev.hivens.raster.api.Raster
import dev.hivens.raster.api.RasterLimits
import dev.hivens.raster.api.RasterSize
import dev.hivens.raster.api.Rasters
import dev.hivens.video.api.Video
import dev.hivens.video.api.VideoEngine
import dev.hivens.video.api.VideoStills
import kotlinx.coroutines.test.runTest
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FrameCoverTest {

    private val black = Raster(8, 8, ByteArray(256))
    private val scene = Raster(8, 8, ByteArray(256) { it.toByte() })

    /** Looks into a video that shows what [frame] says by the position. */
    private class Looked(val frame: (Long) -> Raster?) : VideoEngine {
        val asked = mutableListOf<Long>()
        var closed = false
        override fun open(source: PlaybackSource, want: PlaybackWant, sound: Boolean, quick: Boolean): Video = error("nothing is played for a cover")
        override fun stills(source: PlaybackSource): VideoStills = object : VideoStills {
            override suspend fun at(positionMs: Long, edge: Int): Raster? = frame(positionMs).also { asked += positionMs }
            override fun close() {
                closed = true
            }
        }
    }

    private object Codec : Rasters {
        override fun measure(encoded: ByteArray): RasterSize? = null
        override fun decode(encoded: ByteArray, maxEdge: Int, limits: RasterLimits): Raster? = null
        override fun encodePng(raster: Raster): ByteArray = raster.pixels
    }

    private val file = Path.of("/music/a.mp4")

    @Test
    fun `a black beginning is passed over, and the video is left closed`() = runTest {
        val video = Looked { if (it < 3_000) black else scene }
        assertContentEquals(scene.pixels, frameCover(file, 10_000, video, Codec)?.bytes)
        assertEquals(listOf(1_000L, 3_000L), video.asked)
        assertTrue(video.closed)
    }

    @Test
    fun `sound alone is asked once and has none, and neither does a video of one colour`() = runTest {
        val sound = Looked { null }
        assertNull(frameCover(file, 10_000, sound, Codec))
        assertEquals(1, sound.asked.size)
        assertTrue(sound.closed)
        assertNull(frameCover(file, 10_000, Looked { black }, Codec))
        assertNull(frameCover(file, 10_000, engine = null, codec = Codec))
    }
}

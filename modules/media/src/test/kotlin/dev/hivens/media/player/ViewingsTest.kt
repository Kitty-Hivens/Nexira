package dev.hivens.media.player

import dev.hivens.playback.api.PlaybackPhase
import dev.hivens.playback.api.Playhead
import dev.hivens.raster.api.Raster
import dev.hivens.raster.api.RasterSize
import dev.hivens.video.api.VideoStills
import java.nio.file.Paths
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class ViewingsTest {
    private val engine = PretendedEngine()
    private val viewings = Viewings(engine) { 0L }

    private fun opening(url: String = Stand.URL, sound: Boolean = true) = Opening(url, Paths.get("a.mp4"), sound, paused = false, loop = false, name = "Video")

    @Test
    fun `two places of one address watch one video, which goes with the last of them`() {
        val page = assertNotNull(viewings.take(opening()))
        val window = assertNotNull(viewings.take(opening()))
        assertSame(page, window)
        viewings.release(window)
        assertTrue(engine.opened.single().playback.told.isEmpty())
        viewings.release(page)
        assertEquals(listOf("close"), engine.opened.single().playback.told)
    }

    @Test
    fun `one opened again goes on where it was left, as it was left`() {
        val first = assertNotNull(viewings.take(opening()))
        engine.opened.last().playback.apply { pause(); seek(42_000) }
        viewings.release(first)
        assertNotSame(first, viewings.take(opening()))
        assertEquals(42_000L, engine.opened.last().playback.want.startMs)
        assertTrue(engine.opened.last().playback.want.paused)
    }

    @Test
    fun `one watched to its end begins again`() {
        val first = assertNotNull(viewings.take(opening()))
        engine.opened.last().playback.state.apply { value = value.copy(phase = PlaybackPhase.Ended, playhead = Playhead(100_000)) }
        viewings.release(first)
        val _ = viewings.take(opening())
        assertEquals(0L, engine.opened.last().playback.want.startMs)
    }

    @Test
    fun `one level of sound is for every video, now and later`() {
        val _ = viewings.take(opening())
        viewings.changeSound { Sound(0.3f) }
        assertEquals(0.3f, engine.opened.last().playback.volume)
        val _ = viewings.take(opening("https://example.com/b.mp4"))
        assertEquals(0.3f, engine.opened.last().playback.want.volume)
        viewings.changeSound(Sound::toggled)
        assertEquals(listOf(0f, 0f), engine.opened.map { it.playback.volume })
        viewings.changeSound(Sound::toggled)
        assertEquals(listOf(0.3f, 0.3f), engine.opened.map { it.playback.volume })
        viewings.changeSound { it.turned(-0.5f) }
        viewings.changeSound(Sound::toggled)
        assertEquals(0.5f, viewings.sound.value.heard, "silence turned down to has nothing to go back to")
    }

    @Test
    fun `a build that shows no video has no viewing`() = assertNull(Viewings(engine = null).take(opening()))

    @Test
    fun `a time is short until it needs its hours`() {
        assertEquals("0:00", timeOf(-5))
        assertEquals("4:07", timeOf(247_900))
        assertEquals("1:04:07", timeOf(3_847_000))
    }

    @Test
    fun `a preview has the shape of its video within its room`() {
        assertEquals(176f, previewSize(RasterSize(1920, 1080)).width.value)
        assertEquals(132f, previewSize(RasterSize(1080, 1920)).height.value)
        assertEquals(74.25f, previewSize(RasterSize(1080, 1920)).width.value)
    }

    @Test
    fun `a timeline is asked for pictures by its steps`() {
        val previews = Previews(object : VideoStills {
            override suspend fun at(positionMs: Long, edge: Int): Raster? = null
            override fun close() = Unit
        })
        assertEquals(12_000L, previews.stepOf(12_999, 60_000), "a second at the least")
        assertEquals(8_000L, previews.stepOf(9_000, 600_000), "four in ten minutes")
    }

    @Test
    fun `the light drifts to the picture and arrives`() {
        val black = Raster(1, 1, byteArrayOf(0, 0, 0, -1))
        val white = Raster(1, 1, byteArrayOf(-1, -1, -1, -1))
        var shown = drifted(null, black)
        shown = drifted(shown, white)
        assertEquals(77, shown.pixels[0].toInt() and 0xFF)
        repeat(20) { shown = drifted(shown, white) }
        assertEquals(255, shown.pixels[0].toInt() and 0xFF)
    }

    @Test
    fun `softened, an even picture stays as it is and an edge is spread`() {
        val even = Raster(3, 3, ByteArray(36) { 90 })
        assertTrue(softened(even).pixels.all { it.toInt() == 90 })
        val edge = Raster(2, 1, byteArrayOf(0, 0, 0, -1, -1, -1, -1, -1))
        assertTrue((softened(edge).pixels[0].toInt() and 0xFF) in 60..140)
    }
}

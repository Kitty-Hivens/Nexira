package dev.hivens.media.player

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import dev.hivens.media.api.VideoShow
import dev.hivens.playback.api.PlaybackPhase
import dev.hivens.playback.api.Playhead
import dev.hivens.raster.api.Raster
import dev.hivens.raster.api.RasterSize
import dev.hivens.video.api.VideoStills
import dev.hivens.video.fetch.api.VideoAbout
import java.nio.file.Paths
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class ViewingsTest {
    private val engine = PretendedEngine()
    private val viewings = Viewings(engine) { 0L }

    private fun opening(url: String = Stand.URL, sound: Boolean = true, file: String = "a.mp4", anew: Boolean = false) = Opening(url, Paths.get(file), sound, paused = false, loop = false, name = "Video", anew)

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
    fun `one that is left again before it is open stands on, where it was to begin`() {
        val first = assertNotNull(viewings.take(opening()))
        engine.opened.last().playback.apply { pause(); seek(42_000) }
        viewings.release(first)
        val second = assertNotNull(viewings.take(opening()))
        engine.opened.last().playback.state.apply { value = value.copy(phase = PlaybackPhase.Opening) }
        viewings.release(second)
        val _ = viewings.take(opening())
        assertEquals(42_000L to true, engine.opened.last().playback.want.let { it.startMs to it.paused })
    }

    @Test
    fun `one asked for anew plays from where it was left, whatever it was left as`() {
        val first = assertNotNull(viewings.take(opening()))
        engine.opened.last().playback.apply { seek(42_000); setRate(1.5f) }
        first.repeat(true)
        first.stepAside()
        viewings.release(first)
        val second = assertNotNull(viewings.take(opening(anew = true)))
        val want = engine.opened.last().playback.want
        assertEquals(listOf(42_000L, false, true, 1.5f), listOf(want.startMs, want.paused, want.loop, want.rate))
        assertFalse(second.aside)
        // Another file of the one on screen is not asked for by a press on it.
        engine.opened.last().playback.pause()
        val _ = viewings.take(opening(file = "a-2160.webm", anew = true))
        assertTrue(engine.opened.last().playback.want.paused)
    }

    @Test
    fun `one that stood for another plays when it is turned back to, and one the person paused does not`() {
        val first = assertNotNull(viewings.take(opening()))
        first.stepAside()
        assertEquals(listOf("pause"), engine.opened.last().playback.told)
        viewings.release(first)
        val again = assertNotNull(viewings.take(opening()))
        assertTrue(engine.opened.last().playback.want.paused, "its page shows it standing")
        again.comeBack()
        again.comeBack()
        assertEquals(listOf("play"), engine.opened.last().playback.told)
        again.stepAside()
        again.toggle()
        again.toggle()
        again.comeBack()
        assertEquals(listOf("play", "pause", "play", "pause"), engine.opened.last().playback.told)
        again.stepAside()
        assertFalse(again.aside, "it stood already")
    }

    /** A playback says that it is opening until it is open, whatever it is told meanwhile. */
    private fun ToldPlayback.opening() = state.apply { value = value.copy(phase = PlaybackPhase.Opening) }

    @Test
    fun `a second press plays on what the first one paused, before it is open as well`() {
        val viewing = assertNotNull(viewings.take(opening()))
        val playback = engine.opened.last().playback
        playback.opening()
        viewing.toggle()
        playback.opening()
        assertTrue(viewing.stands)
        viewing.toggle()
        assertEquals(listOf("pause", "play"), playback.told)
        playback.opening()
        assertFalse(viewing.stands)
    }

    @Test
    fun `one that is asked for plays, however it stood`() {
        val viewing = assertNotNull(viewings.take(opening()))
        val playback = engine.opened.last().playback
        viewing.begin()
        assertTrue(playback.told.isEmpty(), "it plays already")
        viewing.toggle()
        viewing.begin()
        assertEquals(listOf("pause", "play"), playback.told)
        playback.end()
        viewing.begin()
        assertEquals("play", playback.told.last())
        assertEquals(PlaybackPhase.Playing, playback.state.value.phase)
    }

    @Test
    fun `another file of it goes on from where the first one is, as fast and as it was left`() {
        val first = assertNotNull(viewings.take(opening()))
        engine.opened.last().playback.apply { pause(); seek(42_000); setRate(1.5f) }
        first.repeat(true)
        // The new one is there before the old one goes, as one place turns from one to the other.
        val second = assertNotNull(viewings.take(opening(file = "a-2160.webm")))
        assertNotSame(first, second)
        val want = engine.opened.last().playback.want
        assertEquals(listOf(42_000L, true, true, 1.5f), listOf(want.startMs, want.paused, want.loop, want.rate))
        viewings.release(first)
        engine.opened.last().playback.seek(50_000)
        viewings.release(second)
        val _ = viewings.take(opening())
        assertEquals(50_000L, engine.opened.last().playback.want.startMs, "the last one says where the video is")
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
    fun `a video is called as its page says, then as it says itself, then by its address`() {
        val url = "https://www.example.com/clips/My_first%20clip.mp4?x=1"
        assertEquals(Caption("My first clip", "example.com", null), captionOf(VideoShow(url), null, emptyMap()))
        assertEquals(Caption("Tag", "Artist", null), captionOf(VideoShow(url), null, mapOf("TITLE" to "Tag", "artist" to "Artist")))
        assertEquals(Caption("Page", "Channel", "p.jpg"), captionOf(VideoShow(url), VideoAbout("Page", "Channel", "p.jpg"), mapOf("title" to "Tag")))
        assertEquals(Caption("Shot", "Channel", "still.png"), captionOf(VideoShow(url, "still.png", "Shot"), VideoAbout("Page", "Channel", "p.jpg"), emptyMap()))
        assertEquals("youtube.com", captionOf(VideoShow("https://www.youtube.com/watch?v=1"), null, emptyMap()).title)
    }

    @Test
    fun `a video among others knows its ends, and one alone knows none`() {
        val videos = listOf("a", "b", "c").map { VideoShow("https://example.com/$it.mp4") }
        val went = ArrayList<VideoShow>()
        assertNull(amongOf(videos[0], videos.take(1), went::add))
        assertNull(amongOf(VideoShow("https://example.com/z.mp4"), videos, went::add))
        assertNull(amongOf(videos[0], videos) { }!!.previous)
        assertNull(amongOf(videos[2], videos) { }!!.next)
        amongOf(videos[1], videos) { went += it }!!.apply { previous!!(); next!!() }
        assertEquals(listOf(videos[0], videos[2]), went)
    }

    @Test
    fun `the look's colour is seen on a dark shade whatever it is`() {
        for (lead in listOf(Color(0xFF10205A), Color.Black, Color(0xFFFF5C8A))) assertTrue(seen(lead, Color.White).luminance() >= 0.22f, "$lead")
        assertEquals(Color(0xFFFF5C8A), seen(Color(0xFFFF5C8A), Color.White), "one that is seen already is left alone")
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

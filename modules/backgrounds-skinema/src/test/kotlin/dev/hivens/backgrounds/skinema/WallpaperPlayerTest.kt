package dev.hivens.backgrounds.skinema

import dev.hivens.playback.api.Picture
import dev.hivens.playback.api.Playback
import dev.hivens.playback.api.PlaybackPhase
import dev.hivens.playback.api.PlaybackSource
import dev.hivens.playback.api.PlaybackState
import dev.hivens.player.api.ChannelClaim
import dev.hivens.player.api.NowPlaying
import dev.hivens.player.api.PlayerCommand
import dev.hivens.player.api.PlayerStatus
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class WallpaperPlayerTest {

    private val file = Path.of("/walls/sea.mp4")
    private val playback = FakePlayback(file)
    private val heard = mutableListOf<Float>()
    private val kept = mutableListOf<Float>()
    private val linked = MutableStateFlow<WallpaperClip?>(null)
    private val picture = MutableStateFlow<Picture?>(null)
    private fun clip() = WallpaperClip(file, { playback }, heard::add, kept::add, volume = 0.6f, picture = picture)

    private fun test(body: suspend (WallpaperPlayer) -> Unit) = runTest(UnconfinedTestDispatcher()) { body(WallpaperPlayer(linked, backgroundScope)) }

    @Test
    fun `a clip asks for the channel only while it is linked`() = test { player ->
        val clip = clip()
        assertEquals(listOf(0.6f), heard, "it sounds on its own")
        assertEquals(ChannelClaim.NONE, player.claim.order.value)
        linked.value = clip
        assertNotEquals(ChannelClaim.NONE, player.claim.order.value)
        assertEquals("sea", player.now.value.track?.title)
        assertFalse("walls" in checkNotNull(player.now.value.track).id, "the desktop is not told where the file is")
        linked.value = null
        assertEquals(ChannelClaim.NONE, player.claim.order.value)
        assertEquals(NowPlaying(), player.now.value)
        assertTrue(playback.closed)
    }

    @Test
    fun `a frame is the cover until the file has one of its own`() = test { player ->
        linked.value = clip()
        assertEquals(null, player.now.value.track?.picture)
        val frame = Picture(byteArrayOf(1))
        picture.value = frame
        assertSame(frame, player.now.value.track?.picture)
        val own = Picture(byteArrayOf(2))
        playback.state.value = playback.state.value.copy(cover = own)
        assertSame(own, player.now.value.track?.picture)
    }

    @Test
    fun `without the channel the sound goes and the picture stays`() = test { player ->
        val clip = clip()
        linked.value = clip
        player.hold(true)
        player.hold(false)
        assertEquals(0f, heard.last())
        assertEquals(emptyList(), playback.calls)
        clip.setLevel(0.2f)
        assertEquals(0f, heard.last(), "a slider moved meanwhile makes no sound")
        player.hold(true)
        assertEquals(0.2f, heard.last())
    }

    @Test
    fun `a volume set from the player is kept with the wallpaper`() = test { player ->
        linked.value = clip()
        player.run(PlayerCommand.SetVolume(0.3f))
        assertEquals(0.3f, player.now.value.volume)
        assertEquals(listOf(0.3f), kept)
    }

    @Test
    fun `stop is the first frame, standing`() = test { player ->
        linked.value = clip()
        playback.state.value = playback.state.value.copy(phase = PlaybackPhase.Playing, durationMs = 5_000)
        assertEquals(PlayerStatus.Playing, player.now.value.status)
        player.run(PlayerCommand.Stop)
        player.run(PlayerCommand.Next)
        assertEquals(listOf("pause", "seek 0"), playback.calls)
    }

    @Test
    fun `a clip let go sounds as loud as it was set`() {
        val clip = clip()
        val link = clip.link()
        clip.hush(true)
        link.close()
        assertEquals(0.6f, heard.last())
        assertEquals(null, WallpaperClip.linked.value)
    }

    private class FakePlayback(file: Path) : Playback {
        override val state = MutableStateFlow(PlaybackState(PlaybackSource.File(file)))
        val calls = mutableListOf<String>()
        var closed = false
        override fun play() { calls += "play" }
        override fun pause() { calls += "pause" }
        override fun seek(positionMs: Long) { calls += "seek $positionMs" }
        override fun setVolume(volume: Float) = Unit
        override fun setLoop(loop: Boolean) = Unit
        override fun setRate(rate: Float) = Unit
        override fun load(source: PlaybackSource) = error("a wallpaper is not switched")
        override fun close() { closed = true }
    }
}

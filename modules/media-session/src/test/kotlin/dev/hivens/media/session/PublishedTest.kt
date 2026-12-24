package dev.hivens.media.session

import dev.hivens.libsound.Capabilities
import dev.hivens.libsound.LoopMode
import dev.hivens.libsound.MediaSession
import dev.hivens.libsound.PlaybackState
import dev.hivens.libsound.SessionCommand
import dev.hivens.libsound.SessionState
import dev.hivens.playback.api.Picture
import dev.hivens.playback.api.Playhead
import dev.hivens.player.api.NowPlaying
import dev.hivens.player.api.PlayerAbility
import dev.hivens.player.api.PlayerCommand
import dev.hivens.player.api.PlayerStatus
import dev.hivens.player.api.RepeatMode
import dev.hivens.player.api.Track
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What the desktop is told over a run, with a session that writes it down. */
@OptIn(ExperimentalCoroutinesApi::class)
class PublishedTest {

    private val song = Track("music-1", "Song", artist = "Somebody")
    private val other = Track("music-2", "Other")
    private val now = MutableStateFlow(NowPlaying())
    private val sessions = mutableListOf<FakeSession>()
    private val ran = mutableListOf<PlayerCommand>()
    private val covers = mutableListOf<Picture>()
    private val session get() = sessions.last()

    private fun test(open: () -> MediaSession? = { FakeSession().also(sessions::add) }, body: suspend TestScope.() -> Unit) =
        runTest(UnconfinedTestDispatcher()) {
            val published = Published(open, { covers += it; "file:///cover-${covers.size}" }, ran::add, UnconfinedTestDispatcher(testScheduler)) { currentTime * 1_000_000 }
            val following = backgroundScope.launch { published.follow(now) }
            body()
            following.cancel()
            assertTrue(sessions.all { it.closed }, "a session is never left behind")
        }

    private fun TestScope.playing(track: Track = song, at: Long = 0, jump: Int = 0) = NowPlaying(
        status = PlayerStatus.Playing, track = track, durationMs = 200_000, queue = listOf(song, other),
        index = if (track == song) 0 else 1,
        playhead = Playhead(at, currentTime * 1_000_000, running = true, jump = jump),
        can = setOf(PlayerAbility.Pause, PlayerAbility.Seek, PlayerAbility.Next, PlayerAbility.Repeat),
    )

    @Test
    fun `a queue only remembered from the last start is not shown`() = test {
        now.value = NowPlaying(status = PlayerStatus.Ready, track = song, queue = listOf(song))
        assertEquals(0, sessions.size)
        now.value = playing()
        assertEquals("Song", session.last.metadata.title)
    }

    @Test
    fun `what was played stays when it stops, and goes when nothing is loaded`() = test {
        now.value = playing()
        now.value = playing().copy(status = PlayerStatus.Ready, playhead = Playhead(jump = 1))
        assertEquals(PlaybackState.PAUSED, session.last.playback)
        assertFalse(session.closed)
        now.value = NowPlaying()
        assertTrue(session.closed)
        now.value = playing()
        assertEquals(2, sessions.size)
    }

    @Test
    fun `the position goes on being said while it plays, and only then`() = test {
        now.value = playing()
        advanceTimeBy(3_500)
        assertEquals(listOf(0L, 1_000_000, 2_000_000, 3_000_000), session.states.map { it.positionMicros })
        now.value = playing().copy(status = PlayerStatus.Paused, playhead = Playhead(3_500))
        val said = session.states.size
        advanceTimeBy(10_000)
        assertEquals(said, session.states.size)
        assertEquals(emptyList(), session.seeks, "playing and pausing are no seeks")
    }

    @Test
    fun `a jump is said as one, and the first of a session is none`() = test {
        now.value = playing(jump = 4)
        assertEquals(emptyList(), session.seeks)
        now.value = playing(at = 90_000, jump = 5)
        now.value = playing(other, jump = 6)
        assertEquals(listOf(90_000_000L, 0L), session.seeks)
    }

    @Test
    fun `a drag of the volume is one word, and a pause is not kept waiting`() = test {
        val paused = playing().copy(status = PlayerStatus.Paused, playhead = Playhead())
        now.value = playing()
        now.value = paused
        val said = session.states.size
        repeat(60) {
            now.value = paused.copy(volume = it / 59f)
            advanceTimeBy(16)
        }
        advanceTimeBy(200)
        assertEquals(said + 1, session.states.size)
        assertEquals(1.0, session.last.volume)
        now.value = playing().copy(volume = 1f)
        assertEquals(PlaybackState.PLAYING, session.last.playback)
    }

    @Test
    fun `a cover is written once, and goes with its track`() = test {
        val picture = Picture(byteArrayOf(1))
        now.value = playing()
        assertNull(session.last.metadata.artUrl)
        now.value = playing(song.copy(picture = picture))
        advanceTimeBy(5_000)
        assertEquals("file:///cover-1", session.last.metadata.artUrl)
        assertEquals(1, covers.size)
        now.value = playing(other, jump = 1)
        assertNull(session.last.metadata.artUrl)
    }

    @Test
    fun `what cannot be done is not offered`() = test {
        now.value = playing().copy(can = emptySet(), repeat = RepeatMode.Queue)
        with(session.last) {
            assertFalse(canPause || canSeek || canGoNext || canGoPrevious)
            assertNull(loop, "a button is drawn for a mode that is off, and none for a mode that is absent")
        }
        now.value = playing().copy(repeat = RepeatMode.Queue)
        assertEquals(LoopMode.PLAYLIST, session.last.loop)
    }

    @Test
    fun `the buttons arrive as commands, listened for before anything is said`() = test {
        now.value = playing()
        assertTrue(session.heardFirst)
        session.press(SessionCommand.PlayPause)
        session.press(SessionCommand.Seek(-5_000_000))
        session.press(SessionCommand.SetPosition("music-1", 30_000_000))
        session.press(SessionCommand.SetLoop(LoopMode.TRACK))
        session.press(SessionCommand.Quit)
        assertEquals(
            listOf(PlayerCommand.Toggle, PlayerCommand.SeekBy(-5_000), PlayerCommand.SeekTo(30_000, "music-1"), PlayerCommand.SetRepeat(RepeatMode.One)),
            ran,
        )
    }

    @Test
    fun `a desktop without sessions is asked once`() {
        var asked = 0
        test(open = { asked++; null }) {
            now.value = playing()
            now.value = playing(other, jump = 1)
            runCurrent()
            assertEquals(1, asked)
        }
    }

    private class FakeSession : MediaSession {
        override val capabilities: Capabilities = Capabilities.NONE
        override val isOpen: Boolean get() = !closed
        val states = mutableListOf<SessionState>()
        val seeks = mutableListOf<Long>()
        val last get() = states.last()
        var closed = false
        var heardFirst = false
        private var handler: ((SessionCommand) -> Unit)? = null

        fun press(command: SessionCommand) = handler!!.invoke(command)

        override fun publish(state: SessionState) {
            states += state
        }

        override fun seeked(positionMicros: Long) {
            seeks += positionMicros
        }

        override fun onCommand(handler: (SessionCommand) -> Unit): () -> Unit {
            heardFirst = states.isEmpty()
            this.handler = handler
            return {}
        }

        override fun close() {
            closed = true
        }
    }
}

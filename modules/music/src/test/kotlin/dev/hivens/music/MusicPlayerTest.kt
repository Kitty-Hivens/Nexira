package dev.hivens.music

import dev.hivens.playback.api.Picture
import dev.hivens.playback.api.Playback
import dev.hivens.playback.api.PlaybackEngine
import dev.hivens.playback.api.PlaybackPhase
import dev.hivens.playback.api.PlaybackSource
import dev.hivens.playback.api.PlaybackState
import dev.hivens.playback.api.PlaybackWant
import dev.hivens.playback.api.Playhead
import dev.hivens.player.api.ChannelClaim
import dev.hivens.player.api.NowPlaying
import dev.hivens.player.api.PlayerAbility
import dev.hivens.player.api.PlayerCommand
import dev.hivens.player.api.PlayerStatus
import dev.hivens.player.api.RepeatMode
import dev.hivens.services.SettingsChange
import dev.hivens.services.SettingsStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class MusicPlayerTest {

    private val a = Path.of("/music/a.flac")
    private val b = Path.of("/music/b.flac")
    private val c = Path.of("/music/c.flac")
    private val engine = FakeEngine()
    private val store = FakeStore()

    private fun TestScope.player(engine: PlaybackEngine? = this@MusicPlayerTest.engine, gone: Set<Path> = emptySet(), coverOf: suspend (Path, Long) -> Picture? = { _, _ -> null }) =
        MusicPlayer(engine, store, { "Music" }, backgroundScope, UnconfinedTestDispatcher(testScheduler), coverOf) { it !in gone }

    private fun test(body: suspend TestScope.() -> Unit) = runTest(UnconfinedTestDispatcher(), testBody = body)

    private val MusicPlayer.shown: NowPlaying get() = now.value
    private val NowPlaying.name get() = track?.title

    // What it opens on.

    @Test
    fun `a queue from the last start is named and ready, and opens nothing`() = test {
        store.value.value = MusicSettings(volume = 0.3f, queue = listOf("$a", "$b"), index = 1, repeat = RepeatMode.Queue)
        val player = player()
        assertEquals("b", player.shown.name)
        assertEquals(PlayerStatus.Ready, player.shown.status)
        assertEquals(0.3f, player.shown.volume)
        assertEquals(RepeatMode.Queue, player.shown.repeat)
        assertEquals(emptyList(), engine.opened)
        assertNotEquals(ChannelClaim.NONE, player.claim.order.value, "it shows in the player")

        player.run(PlayerCommand.Play)
        assertEquals(PlaybackWant(paused = false, volume = 0.3f, name = "Music"), engine.last.want)
        assertEquals(PlaybackSource.File(b), engine.last.source)
    }

    @Test
    fun `an entry whose file has gone goes with it, and the loaded one stays the loaded one`() = test {
        store.value.value = MusicSettings(queue = listOf("$a", "$b", "$c"), index = 2)
        val player = player(gone = setOf(a))
        assertEquals(listOf("b", "c"), player.shown.queue.map { it.title })
        assertEquals("c", player.shown.name)
    }

    // Its cover.

    @Test
    fun `a file that carries no cover shows the one made for it, asked for once, and keeps it when it is stopped`() = test {
        val frame = Picture(byteArrayOf(1))
        val asked = mutableListOf<Pair<Path, Long>>()
        val player = player(coverOf = { file, durationMs -> asked += file to durationMs; frame })
        player.run(PlayerCommand.Open(listOf(a)))
        player.run(PlayerCommand.Play)
        assertNull(player.shown.track?.picture, "nothing is looked into before the file is open")
        engine.last.opened(9_000)
        assertSame(frame, player.shown.track?.picture)
        player.run(PlayerCommand.Pause)
        player.run(PlayerCommand.Play)
        player.run(PlayerCommand.Stop)
        assertSame(frame, player.shown.track?.picture)
        assertEquals(listOf(a to 9_000L), asked)
    }

    @Test
    fun `the cover of the file itself goes before a frame, which is not made then`() = test {
        val own = Picture(byteArrayOf(2))
        val player = player(coverOf = { _, _ -> error("nobody asks") })
        player.run(PlayerCommand.Open(listOf(a)))
        engine.last.opened(9_000, cover = own)
        assertSame(own, player.shown.track?.picture)
    }

    @Test
    fun `a cover that comes after its entry was left is not shown on the next one`() = test {
        val late = CompletableDeferred<Picture?>()
        val player = player(coverOf = { file, _ -> if (file == a) late.await() else null })
        player.run(PlayerCommand.Open(listOf(a, b)))
        engine.last.opened(9_000)
        player.run(PlayerCommand.Next)
        engine.last.opened(5_000)
        late.complete(Picture(byteArrayOf(3)))
        assertEquals("b", player.shown.name)
        assertNull(player.shown.track?.picture)
    }

    @Test
    fun `a level out of range is brought into it`() = test {
        store.value.value = MusicSettings(volume = 7f)
        assertEquals(1f, player().shown.volume)
    }

    // Opening and adding.

    @Test
    fun `opening loads the first file and makes no sound`() = test {
        val player = player()
        player.run(PlayerCommand.Open(listOf(a, b)))
        assertTrue(engine.last.want.paused)
        engine.last.opened(60_000)
        assertEquals(PlayerStatus.Ready, player.shown.status)
        assertEquals("a", player.shown.name)
        assertEquals(60_000, player.shown.durationMs)
        assertEquals(listOf("$a", "$b"), store.value.value.queue)
    }

    @Test
    fun `opening onto a playing track plays on, in the player that is open`() = test {
        val player = playing(a)
        player.run(PlayerCommand.Open(listOf(b)))
        engine.last.opened(10_000)
        assertEquals(PlayerStatus.Playing, player.shown.status)
        assertEquals("b", player.shown.name)
        assertEquals(1, engine.opened.size)
    }

    @Test
    fun `opening takes the channel, and adding to an empty queue only stands by`() = test {
        val other = ChannelClaim().also { it.take() }
        val player = player()
        player.run(PlayerCommand.Enqueue(listOf(a)))
        assertTrue(player.claim.order.value < other.order.value)
        assertEquals("a", player.shown.name)
        player.run(PlayerCommand.Open(listOf(b)))
        assertTrue(player.claim.order.value > other.order.value)
    }

    @Test
    fun `adding leaves what plays alone`() = test {
        val player = playing(a)
        player.run(PlayerCommand.Enqueue(listOf(b, a)))
        assertEquals("a", player.shown.name)
        assertEquals(emptyList(), engine.last.loaded)
        assertEquals(3, player.shown.queue.map { it.id }.toSet().size, "one file twice is two entries")
    }

    // Going through the queue.

    @Test
    fun `a finished track hands over to the next, and is never called paused between them`() = test {
        val player = playing(a, b)
        val seen = mutableListOf<PlayerStatus>()
        val watching = backgroundScope.launch { player.now.collect { seen += it.status } }
        engine.last.end()
        engine.last.opened(10_000)
        assertEquals("b", player.shown.name)
        assertEquals(setOf(PlayerStatus.Playing), seen.toSet())
        assertEquals(1, engine.opened.size)
        watching.cancel()
    }

    @Test
    fun `the end of the queue gives the sound back and keeps the track with its tags`() = test {
        val player = playing(a, tags = mapOf("title" to "Song"))
        engine.last.end()
        assertTrue(engine.last.closed)
        assertEquals(PlayerStatus.Ready, player.shown.status)
        assertEquals("Song", player.shown.name)
        assertEquals(0, player.shown.playhead.at(System.nanoTime()))
        player.run(PlayerCommand.Play)
        assertEquals(2, engine.opened.size)
        assertFalse(engine.last.want.paused)
    }

    @Test
    fun `the queue goes round where the mode says so`() = test {
        val player = playing(a, b)
        player.run(PlayerCommand.SetRepeat(RepeatMode.Queue))
        player.run(PlayerCommand.Next)
        engine.last.opened(10_000)
        engine.last.end()
        assertEquals("a", player.shown.name)
        assertEquals(PlayerStatus.Playing, player.shown.status)
    }

    @Test
    fun `one track repeats in the player, which turns the lap itself`() = test {
        val player = playing(a, b)
        player.run(PlayerCommand.SetRepeat(RepeatMode.One))
        assertTrue(engine.last.looping)
        assertEquals(RepeatMode.One, store.value.value.repeat)
        // Asked for after the player had decided the end.
        engine.last.end()
        assertEquals("a", player.shown.name)
        assertEquals(listOf("play"), engine.last.calls.takeLast(1))
        player.run(PlayerCommand.SetRepeat(RepeatMode.Off))
        assertFalse(engine.last.looping)
    }

    @Test
    fun `a skip keeps whether it sounded`() = test {
        val player = playing(a, b)
        player.run(PlayerCommand.Pause)
        assertEquals(PlayerStatus.Paused, player.shown.status)
        player.run(PlayerCommand.Next)
        engine.last.opened(10_000)
        assertEquals("b", player.shown.name)
        assertEquals(PlayerStatus.Ready, player.shown.status)
        player.run(PlayerCommand.PlayAt(0))
        engine.last.opened(10_000)
        assertEquals("a", player.shown.name)
        assertEquals(PlayerStatus.Playing, player.shown.status)
    }

    @Test
    fun `dropping an entry before the loaded one moves nothing that sounds`() = test {
        val player = playing(a, b)
        player.run(PlayerCommand.Next)
        engine.last.opened(10_000)
        val loaded = engine.last.loaded.size
        player.run(PlayerCommand.RemoveAt(0))
        assertEquals(0, player.shown.index)
        assertEquals("b", player.shown.name)
        assertEquals(loaded, engine.last.loaded.size)
    }

    @Test
    fun `dropping the loaded entry plays what took its place`() = test {
        val player = playing(a, b)
        player.run(PlayerCommand.RemoveAt(0))
        engine.last.opened(10_000)
        assertEquals("b", player.shown.name)
        assertEquals(PlayerStatus.Playing, player.shown.status)
    }

    @Test
    fun `emptying the queue leaves nothing loaded, open or asked for`() = test {
        val player = playing(a)
        player.run(PlayerCommand.RemoveAt(0))
        assertEquals(PlayerStatus.Empty, player.shown.status)
        assertNull(player.shown.track)
        assertTrue(engine.last.closed)
        assertEquals(ChannelClaim.NONE, player.claim.order.value)
        assertEquals(emptyList(), store.value.value.queue)
    }

    @Test
    fun `a pause button does not blink while the engine starts`() = test {
        val player = playing(a)
        player.run(PlayerCommand.Pause)
        engine.last.slow = true
        val seen = mutableListOf<PlayerStatus>()
        val watching = backgroundScope.launch { player.now.collect { seen += it.status } }
        player.run(PlayerCommand.Play)
        engine.last.opened(60_000)
        assertEquals(listOf(PlayerStatus.Paused, PlayerStatus.Playing), seen.distinct())
        player.run(PlayerCommand.Pause)
        player.run(PlayerCommand.Play)
        player.run(PlayerCommand.Pause)
        assertEquals(PlayerStatus.Paused, player.shown.status, "a pause wins over a start still on its way")
        watching.cancel()
    }

    // Moving.

    @Test
    fun `a move in a track that is not open opens it silent, there`() = test {
        store.value.value = MusicSettings(queue = listOf("$a"), index = 0)
        val player = player()
        player.run(PlayerCommand.SeekTo(5_000))
        assertTrue(engine.last.want.paused)
        assertEquals(5_000, engine.last.sought)
        assertEquals(PlayerStatus.Ready, player.shown.status)
    }

    @Test
    fun `a move meant for a track that has gone does nothing`() = test {
        val player = playing(a, b)
        val was = player.shown.track!!.id
        player.run(PlayerCommand.Next)
        player.run(PlayerCommand.SeekTo(5_000, track = was))
        assertNull(engine.last.sought)
        player.run(PlayerCommand.SeekTo(5_000, track = player.shown.track!!.id))
        assertEquals(5_000, engine.last.sought)
    }

    @Test
    fun `another file is a jump, whichever player plays it`() = test {
        val player = playing(a)
        val first = player.shown.playhead.jump
        player.run(PlayerCommand.Stop)
        val stopped = player.shown.playhead.jump
        player.run(PlayerCommand.Play)
        assertTrue(first < stopped && stopped < player.shown.playhead.jump)
    }

    // The channel.

    @Test
    fun `without the channel it is quiet where it was, and with it back it does not start`() = test {
        val player = playing(a)
        player.hold(false)
        assertEquals(PlayerStatus.Paused, player.shown.status)
        player.hold(true)
        assertEquals(PlayerStatus.Paused, player.shown.status)
        assertFalse(engine.last.closed)
    }

    @Test
    fun `stopping gives the sound and the turn back`() = test {
        val other = ChannelClaim().also { it.take() }
        val player = playing(a)
        assertTrue(player.claim.order.value > other.order.value)
        player.run(PlayerCommand.Stop)
        assertTrue(player.claim.order.value < other.order.value)
        assertTrue(engine.last.closed)
        assertEquals(PlayerStatus.Ready, player.shown.status)
    }

    // Before the file is open, which takes as long as the sound server does.

    @Test
    fun `stopped before its file is open it gives the sound back, and what comes of the file late is nothing`() = test {
        val player = opening(a)
        player.run(PlayerCommand.Stop)
        assertTrue(engine.last.closed)
        engine.last.opened(60_000)
        assertEquals(PlayerStatus.Ready, player.shown.status)
        player.run(PlayerCommand.Play)
        assertEquals(2, engine.opened.size)
    }

    @Test
    fun `another player that takes the channel before the file is open finds it paused`() = test {
        val player = opening(a)
        player.hold(false)
        assertEquals("pause", engine.last.calls.last())
        engine.last.opened(60_000)
        assertEquals(PlayerStatus.Paused, player.shown.status)
    }

    @Test
    fun `presses in a row before the file is open come to the last of them, in one player`() = test {
        val player = opening(a)
        for (status in listOf(PlayerStatus.Paused, PlayerStatus.Playing, PlayerStatus.Paused, PlayerStatus.Playing)) {
            player.run(PlayerCommand.Toggle)
            assertEquals(status, player.shown.status)
        }
        engine.last.opened(60_000)
        assertEquals(PlayerStatus.Playing, player.shown.status)
        assertEquals(1, engine.opened.size)
    }

    // What goes wrong.

    @Test
    fun `a file that cannot be played says so, and play tries it again`() = test {
        val player = playing(a, b)
        engine.last.fail()
        assertEquals(PlayerStatus.Failed, player.shown.status)
        assertEquals("a", player.shown.name, "it is not skipped without a word")
        player.run(PlayerCommand.Play)
        engine.last.opened(10_000)
        assertEquals(PlayerStatus.Playing, player.shown.status)
    }

    @Test
    fun `a build without an engine keeps the queue and says it cannot play`() = test {
        val player = player(engine = null)
        player.run(PlayerCommand.Open(listOf(a)))
        assertEquals(PlayerStatus.Ready, player.shown.status)
        player.run(PlayerCommand.Play)
        assertEquals(PlayerStatus.Failed, player.shown.status)
    }

    @Test
    fun `a step off a file that cannot be played plays the next one`() = test {
        val player = playing(a, b)
        engine.last.fail()
        player.run(PlayerCommand.Next)
        engine.last.opened(10_000)
        assertEquals("b", player.shown.name)
        assertEquals(PlayerStatus.Playing, player.shown.status)
    }

    /** During a call a phone gives no focus, and nothing is said of the play that was refused. */
    @Test
    fun `a play the system refused is shown as paused after a moment`() = test {
        val player = playing(a)
        player.run(PlayerCommand.Pause)
        engine.last.slow = true
        player.run(PlayerCommand.Play)
        assertEquals(PlayerStatus.Playing, player.shown.status)
        advanceTimeBy(3_100)
        assertEquals(PlayerStatus.Paused, player.shown.status)
    }

    @Test
    fun `the end of the queue gives the turn back`() = test {
        val other = ChannelClaim().also { it.take() }
        val player = playing(a)
        engine.last.end()
        assertTrue(player.claim.order.value < other.order.value)
        assertEquals("a", player.shown.name)
    }

    // What is offered and what is kept.

    @Test
    fun `what cannot be done is not offered`() = test {
        val player = player()
        assertEquals(emptySet(), player.shown.can)
        player.run(PlayerCommand.Open(listOf(a, b)))
        assertFalse(PlayerAbility.Seek in player.shown.can, "nothing is known of its length")
        engine.last.opened(10_000)
        assertTrue(player.shown.can.containsAll(listOf(PlayerAbility.Seek, PlayerAbility.Next, PlayerAbility.Pause)))
        assertFalse(PlayerAbility.Previous in player.shown.can)
        engine.last.live()
        assertFalse(PlayerAbility.Pause in player.shown.can || PlayerAbility.Seek in player.shown.can)
    }

    @Test
    fun `a drag of the volume is heard at once and written once`() = test {
        val player = playing(a)
        val writes = store.writes
        repeat(20) { player.run(PlayerCommand.SetVolume(it / 20f)) }
        assertEquals(0.95f, engine.last.level)
        assertEquals(0.95f, player.shown.volume)
        assertEquals(writes, store.writes)
        advanceTimeBy(600)
        assertEquals(writes + 1, store.writes)
        assertEquals(0.95f, store.value.value.volume)
    }

    private fun TestScope.opening(vararg files: Path): MusicPlayer {
        val player = player()
        player.run(PlayerCommand.Open(files.toList()))
        player.run(PlayerCommand.Play)
        assertEquals(PlayerStatus.Playing, player.shown.status, "a play button does not come back while it opens")
        return player
    }

    private fun TestScope.playing(vararg files: Path, tags: Map<String, String> = emptyMap()): MusicPlayer {
        val player = player()
        player.run(PlayerCommand.Open(files.toList()))
        player.run(PlayerCommand.Play)
        engine.last.opened(60_000, tags)
        assertEquals(PlayerStatus.Playing, player.shown.status)
        return player
    }

    private class FakeStore : SettingsStore<MusicSettings> {
        override val value = MutableStateFlow(MusicSettings())
        override val readOnly = false
        var writes = 0
        override fun update(change: SettingsChange<MusicSettings>) {
            writes++
            value.value = change.apply(value.value)
        }
    }

    private class FakeEngine : PlaybackEngine {
        val opened = mutableListOf<FakePlayback>()
        val last get() = opened.last()
        override fun open(source: PlaybackSource, want: PlaybackWant): Playback = FakePlayback(source, want).also(opened::add)
    }

    private class FakePlayback(source: PlaybackSource, val want: PlaybackWant) : Playback {
        override val state = MutableStateFlow(PlaybackState(source))
        val source get() = state.value.source
        val calls = mutableListOf<String>()
        val loaded = mutableListOf<PlaybackSource>()
        var level = want.volume
        var looping = want.loop
        var sought: Long? = null
        var closed = false

        /** Whether a play takes until [opened] to show. */
        var slow = false
        private var paused = want.paused

        fun opened(durationMs: Long, tags: Map<String, String> = mapOf("encoder" to "x"), cover: Picture? = null) {
            state.value = state.value.copy(phase = if (paused) PlaybackPhase.Paused else PlaybackPhase.Playing, durationMs = durationMs, tags = tags, cover = cover)
        }

        fun end() {
            state.value = state.value.copy(phase = PlaybackPhase.Ended)
        }

        fun fail() {
            state.value = state.value.copy(phase = PlaybackPhase.Failed, failure = IllegalStateException("no decoder"))
        }

        fun live() {
            state.value = state.value.copy(live = true, durationMs = null)
        }

        override fun play() {
            calls += "play"
            paused = false
            if (slow) return
            if (state.value.phase == PlaybackPhase.Paused || state.value.phase == PlaybackPhase.Ended) state.value = state.value.copy(phase = PlaybackPhase.Playing)
        }

        override fun pause() {
            calls += "pause"
            paused = true
            if (state.value.phase == PlaybackPhase.Playing) state.value = state.value.copy(phase = PlaybackPhase.Paused)
        }

        override fun seek(positionMs: Long) {
            sought = positionMs
        }

        override fun setVolume(volume: Float) {
            level = volume
        }

        override fun setRate(rate: Float) = Unit

        override fun setLoop(loop: Boolean) {
            looping = loop
        }

        override fun load(source: PlaybackSource) {
            loaded += source
            state.value = PlaybackState(source, playhead = Playhead(jump = state.value.playhead.jump + 1))
        }

        override fun close() {
            closed = true
        }
    }
}

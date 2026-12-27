package dev.hivens.skinema.playback

import dev.hivens.playback.api.PlaybackPhase
import dev.hivens.playback.api.PlaybackSource
import dev.hivens.playback.api.PlaybackWant
import dev.hivens.skinema.player.VideoPlayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.withTimeoutOrNull
import java.nio.file.Path
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** What a playback says of a player, on a clock the test turns: every wait here takes no time. */
@OptIn(ExperimentalCoroutinesApi::class)
class SkinemaPlaybackTest {

    private val time = TestCoroutineScheduler()
    private val now: Long get() = time.currentTime * 1_000_000
    private val decks = mutableListOf<FakeDeck>()
    private val song = PlaybackSource.File(Path.of("song.flac"))
    private val next = PlaybackSource.File(Path.of("next.flac"))
    private val clip = PlaybackSource.File(Path.of("clip.mp4"))
    private var playback: SkinemaPlayback? = null

    private fun open(want: PlaybackWant = PlaybackWant(), decks: Decks = Decks { source, w -> FakeDeck(source, w).also(this.decks::add) }) =
        SkinemaPlayback(song, want, decks, StandardTestDispatcher(time)) { now }.also { playback = it; time.runCurrent() }

    private val deck get() = decks.last()
    private val SkinemaPlayback.position get() = state.value.playhead.at(now)

    @AfterTest
    fun close() {
        playback?.close()
    }

    @Test
    fun `it is opening until the player has it, and then plays`() {
        val p = open()
        assertEquals(PlaybackPhase.Opening, p.state.value.phase)
        deck.opened(durationMs = 60_000, tags = mapOf("title" to "Song"))
        time.runCurrent()
        assertEquals(PlaybackPhase.Playing, p.state.value.phase)
        assertEquals(60_000, p.state.value.durationMs)
        assertEquals("Song", p.state.value.tags["title"])
    }

    @Test
    fun `the position moves with nothing published, and the player is hardly asked`() {
        val p = playing()
        val asked = deck.asked
        val shown = p.state.value
        time.advanceTimeBy(8_000)
        assertEquals(8_000, p.position)
        assertSame(shown, p.state.value)
        time.advanceTimeBy(42_000)
        assertEquals(50_000, p.position)
        assertTrue(deck.asked - asked <= 14, "asked ${deck.asked - asked} times in fifty seconds")
        val settled = deck.asked
        time.advanceTimeBy(9_000)
        assertTrue(deck.asked - settled <= 2, "a position is worked out, not asked for")
    }

    @Test
    fun `a sound that begins late is not run ahead of`() {
        val p = playing()
        deck.stall(400)
        time.advanceTimeBy(1_000)
        assertEquals(600, p.position)
        assertEquals(0, p.state.value.playhead.jump, "it is no jump")
    }

    @Test
    fun `a stall later on is found within a few seconds`() {
        val p = playing()
        time.advanceTimeBy(25_000)
        deck.stall(300)
        time.advanceTimeBy(5_500)
        assertEquals(30_200, p.position)
    }

    @Test
    fun `a pause stands and a resume goes on from there`() {
        val p = playing()
        time.advanceTimeBy(5_000)
        p.pause()
        time.advanceTimeBy(30_000)
        assertEquals(PlaybackPhase.Paused, p.state.value.phase)
        assertEquals(5_000, p.position)
        p.play()
        time.advanceTimeBy(1_000)
        assertEquals(6_000, p.position)
        assertEquals(0, p.state.value.playhead.jump, "neither is a jump")
    }

    @Test
    fun `at another speed the position goes as fast, to the end and into the next source`() {
        val p = playing()
        time.advanceTimeBy(10_000)
        p.setRate(1.5f)
        assertEquals(10_000, p.position)
        time.advanceTimeBy(10_000)
        assertEquals(25_000, p.position)
        assertEquals(0, p.state.value.playhead.jump, "it is no jump")
        p.pause()
        time.advanceTimeBy(5_000)
        p.play()
        time.advanceTimeBy(2_000)
        assertEquals(28_000, p.position)
        time.advanceTimeBy(21_500)
        assertEquals(PlaybackPhase.Ended, p.state.value.phase, "32 seconds take a third less")
        p.load(next)
        deck.switched(durationMs = 60_000)
        time.advanceTimeBy(2_000)
        assertEquals(3_000, p.position)
        p.setRate(9f)
        assertEquals(4f, p.state.value.playhead.rate, "no faster than can be understood")
    }

    @Test
    fun `a speed changed past the playback is taken up, as a wallpaper changes it`() {
        val p = playing()
        time.advanceTimeBy(2_000)
        deck.setRate(2f)
        time.advanceTimeBy(5_000)
        assertEquals(2f, p.state.value.playhead.rate)
        assertEquals(12_000, p.position)
    }

    @Test
    fun `a new player is as fast as the one before it`() {
        val p = open(PlaybackWant(rate = 2f))
        deck.opened(durationMs = 60_000)
        time.advanceTimeBy(3_000)
        assertEquals(6_000, p.position)
    }

    @Test
    fun `a seek shows at once, is one jump, and is confirmed where the player lands`() {
        val p = playing()
        deck.landing = 300
        p.seek(30_000)
        assertEquals(30_000, p.position, "before the player has moved")
        assertEquals(1, p.state.value.playhead.jump)
        time.runCurrent()
        assertEquals(PlaybackPhase.Playing, p.state.value.phase, "a pause button does not flicker over a seek")
        time.advanceTimeBy(1_300)
        assertEquals(31_000, p.position)
        assertEquals(1, p.state.value.playhead.jump)
    }

    @Test
    fun `a seek whose player is slow to move does not hide the end that follows`() {
        val p = playing()
        deck.landing = 700
        p.seek(58_000)
        time.advanceTimeBy(3_500)
        assertEquals(PlaybackPhase.Ended, p.state.value.phase)
        assertFalse(p.state.value.playhead.running)
        assertEquals(60_000, p.position)
    }

    @Test
    fun `a seek the player does not announce moves the lap that is waited for`() {
        val p = playing(PlaybackWant(loop = true))
        time.advanceTimeBy(1_000)
        p.seek(59_000)
        time.advanceTimeBy(2_000)
        assertEquals(1_000, p.position)
        assertEquals(2, p.state.value.playhead.jump, "the seek and the lap")
    }

    @Test
    fun `a seek past the end is one to the end, and one below the start is one to the start`() {
        val p = playing()
        p.seek(500_000)
        assertEquals(60_000, deck.soughtMs)
        p.seek(-5)
        assertEquals(0, deck.soughtMs)
    }

    @Test
    fun `a lap is a jump though the player's state never changes`() {
        val p = playing(PlaybackWant(loop = true))
        time.advanceTimeBy(59_000)
        assertEquals(0, p.state.value.playhead.jump)
        time.advanceTimeBy(2_000)
        assertEquals(1_000, p.position)
        assertEquals(1, p.state.value.playhead.jump)
    }

    @Test
    fun `the end stands on the duration, and play starts it again`() {
        val p = playing()
        time.advanceTimeBy(61_000)
        assertEquals(PlaybackPhase.Ended, p.state.value.phase)
        assertEquals(60_000, p.position)
        p.play()
        time.advanceTimeBy(1_000 + SWITCH_MS)
        assertEquals(PlaybackPhase.Playing, p.state.value.phase)
        assertEquals(1_000, p.position)
    }

    @Test
    fun `the end of the time before is not taken for an end of the one asked for`() {
        val p = playing()
        time.advanceTimeBy(61_000)
        val phases = mutableListOf(p.state.value.phase)
        p.load(song)
        repeat(20) {
            time.advanceTimeBy(5)
            if (p.state.value.phase != phases.last()) phases += p.state.value.phase
        }
        assertEquals(listOf(PlaybackPhase.Ended, PlaybackPhase.Opening, PlaybackPhase.Playing), phases)
        assertEquals(1, decks.size)
    }

    @Test
    fun `a player with a picture is brought back from its end by a seek`() {
        val p = playing()
        deck.revives = true
        time.advanceTimeBy(61_000)
        p.play()
        time.advanceTimeBy(1_000)
        assertEquals(PlaybackPhase.Playing, p.state.value.phase)
        assertEquals(1_000, p.position)
        assertEquals(1, decks.size)
    }

    @Test
    fun `a move after the end stands there and waits for play`() {
        val p = playing()
        time.advanceTimeBy(61_000)
        p.seek(20_000)
        assertEquals(20_000, p.position, "before there is a player to move")
        time.runCurrent()
        assertTrue(deck.want.paused, "no sound leaves for a scrubber")
        deck.opened(durationMs = 60_000, at = 20_000)
        time.advanceTimeBy(3_000)
        assertEquals(PlaybackPhase.Paused, p.state.value.phase)
        assertEquals(20_000, p.position)
        p.play()
        time.advanceTimeBy(1_000)
        assertEquals(21_000, p.position)
    }

    @Test
    fun `a file taken in silence gets a player of its own, which says why`() {
        val p = playing()
        p.load(next)
        deck.silent = true
        deck.switched(durationMs = 0)
        time.runCurrent()
        assertEquals(2, decks.size)
        val cause = IllegalStateException("no such file")
        deck.set(VideoPlayer.State.Failed(cause))
        time.runCurrent()
        assertEquals(PlaybackPhase.Failed, p.state.value.phase)
        assertSame(cause, p.state.value.failure)
    }

    @Test
    fun `a machine with no sound device opens each file once`() {
        val p = open()
        deck.silent = true
        deck.opened(durationMs = 60_000)
        time.advanceTimeBy(5_000)
        assertEquals(1, decks.size)
        assertEquals(5_000, p.position)
    }

    @Test
    fun `another source goes to the same player, and nothing of the one before is left`() {
        val p = playing()
        time.advanceTimeBy(5_000)
        p.load(next)
        assertEquals(next, p.state.value.source)
        assertEquals(emptyMap(), p.state.value.tags)
        assertEquals(0, p.position)
        time.runCurrent()
        assertEquals(PlaybackPhase.Opening, p.state.value.phase)
        deck.switched(durationMs = 10_000)
        time.advanceTimeBy(2_000)
        assertEquals(1, decks.size, "the player is kept")
        assertEquals(PlaybackPhase.Playing, p.state.value.phase)
        assertEquals(2_000, p.position)
        assertEquals(10_000, p.state.value.durationMs)
    }

    @Test
    fun `the same source again starts from its beginning`() {
        val p = playing()
        time.advanceTimeBy(5_000)
        p.load(song)
        time.advanceTimeBy(1_000 + SWITCH_MS)
        assertEquals(PlaybackPhase.Playing, p.state.value.phase)
        assertEquals(1_000, p.position)
    }

    @Test
    fun `a source the player refuses gets a player of its own, as loud and as paused as the last`() {
        val p = playing()
        p.setVolume(0.3f)
        p.pause()
        p.load(clip)
        val first = deck
        first.refuse(IllegalArgumentException("another shape"))
        time.runCurrent()
        assertNotSame(first, deck)
        assertTrue(first.closed)
        assertEquals(clip, deck.source)
        assertEquals(PlaybackWant(paused = true, volume = 0.3f), deck.want)
    }

    @Test
    fun `a file that does not open fails, and the next one plays`() {
        val p = open()
        val cause = IllegalStateException("no decoder")
        deck.set(VideoPlayer.State.Failed(cause))
        time.runCurrent()
        assertEquals(PlaybackPhase.Failed, p.state.value.phase)
        assertSame(cause, p.state.value.failure)
        p.load(next)
        time.runCurrent()
        deck.opened(10_000)
        time.runCurrent()
        assertEquals(2, decks.size, "a failed player is gone and another is opened")
        assertEquals(PlaybackPhase.Playing, p.state.value.phase)
        assertEquals(null, p.state.value.failure)
    }

    /** Skinema waits by holding a thread, which no other test here does, and a wait nothing ends must still be let go. */
    @Test
    fun `a player that waits for good does not keep the next one from being followed`() {
        val opened = CopyOnWriteArrayList<FakeDeck>()
        val p = SkinemaPlayback(song, PlaybackWant(), { source, w -> FakeDeck(source, w, holding = true).also(opened::add) }, Dispatchers.IO, System::nanoTime)
        playback = p
        await { opened.size == 1 }
        opened.last().set(VideoPlayer.State.Failed(IllegalStateException("no decoder")))
        await { p.state.value.phase == PlaybackPhase.Failed }
        p.load(next)
        await { opened.size == 2 }
        opened.last().opened(durationMs = 10_000)
        await { p.state.value.phase == PlaybackPhase.Playing }
        assertEquals(2, opened.size)
    }

    private fun await(seen: () -> Boolean) {
        val until = System.nanoTime() + 5_000_000_000
        while (!seen()) {
            assertTrue(System.nanoTime() < until, "not seen in five seconds")
            Thread.sleep(2)
        }
    }

    @Test
    fun `natives that do not load are a failure and not a throw`() {
        val p = open(decks = { _, _ -> throw UnsatisfiedLinkError("no libavcodec") })
        assertEquals(PlaybackPhase.Failed, p.state.value.phase)
        p.play()
        p.seek(5)
        p.load(next)
        time.runCurrent()
        assertEquals(PlaybackPhase.Failed, p.state.value.phase)
    }

    // While the sound server has not answered.

    /** A playback whose players are made once [answer] is let go, one after another, and what [meanwhile] asks of it before that. */
    private fun opening(want: PlaybackWant = PlaybackWant(), meanwhile: (SkinemaPlayback) -> Unit): Pair<SkinemaPlayback, List<FakeDeck>> {
        val answer = CountDownLatch(1)
        val asked = CountDownLatch(1)
        val made = CopyOnWriteArrayList<FakeDeck>()
        val p = SkinemaPlayback(song, want, { source, w -> asked.countDown(); val _ = answer.await(5, TimeUnit.SECONDS); FakeDeck(source, w).also(made::add) }, Dispatchers.IO) { now }
        playback = p
        asked.await()
        meanwhile(p)
        assertEquals(PlaybackPhase.Opening, p.state.value.phase)
        assertEquals(emptyList(), made.toList(), "nothing waited for the player")
        answer.countDown()
        await { made.isNotEmpty() }
        return p to made
    }

    @Test
    fun `whoever opens a file does not wait for its player`() {
        val (p, made) = opening { }
        made.single().opened(durationMs = 60_000)
        await { p.state.value.phase == PlaybackPhase.Playing }
        assertEquals(emptyList(), made.single().told, "it was opened as it is wanted")
    }

    @Test
    fun `one that is closed before its player is there leaves nothing sounding`() {
        val (p, made) = opening { it.close(); it.play() }
        await { made.single().closed }
        assertEquals(1, made.size)
        assertEquals(PlaybackPhase.Opening, p.state.value.phase, "nobody follows it")
    }

    @Test
    fun `a pause before the player is there stands`() {
        val (p, made) = opening { it.pause() }
        await { made.single().told == listOf("pause") }
        made.single().opened(durationMs = 60_000)
        await { p.state.value.phase == PlaybackPhase.Paused }
        p.play()
        await { p.state.value.phase == PlaybackPhase.Playing }
    }

    @Test
    fun `presses in a row before the player is there come to the last of them, and to one player`() {
        val (p, made) = opening(PlaybackWant(paused = true)) { repeat(3) { _ -> it.play(); it.pause() }; it.play(); it.setVolume(0.3f); it.setLoop(true); it.setRate(2f) }
        await { made.single().told == listOf("resume", "volume 0.3", "loop true", "rate 2.0") }
        made.single().opened(durationMs = 60_000)
        await { p.state.value.phase == PlaybackPhase.Playing }
        assertEquals(1, made.size)
    }

    @Test
    fun `a move before the player is there is shown at once and made as it comes`() {
        val (_, made) = opening { it.seek(20_000); assertEquals(20_000, it.position) }
        await { made.single().soughtMs == 20_000L }
    }

    @Test
    fun `another source before the player is there closes the first and plays the second`() {
        val (p, made) = opening { it.load(next) }
        await { made.size == 2 }
        assertTrue(made.first().closed)
        assertEquals(next, made.last().source)
        made.last().opened(durationMs = 10_000)
        await { p.state.value.phase == PlaybackPhase.Playing }
        assertFalse(made.last().closed)
    }

    @Test
    fun `a live source is neither paused nor moved`() {
        val p = open()
        deck.seekable = false
        deck.opened(durationMs = null)
        time.advanceTimeBy(1_000)
        assertTrue(p.state.value.live)
        p.pause()
        p.seek(10)
        time.advanceTimeBy(1_000)
        assertEquals(PlaybackPhase.Playing, p.state.value.phase)
        assertEquals(2_000, p.position)
    }

    @Test
    fun `closing lets the player go, and nothing asked after it comes back`() {
        val p = playing()
        p.close()
        p.play()
        p.load(next)
        p.close()
        assertTrue(deck.closed)
        assertEquals(1, decks.size)
        assertFalse(deck.state == VideoPlayer.State.Opening)
    }

    private fun playing(want: PlaybackWant = PlaybackWant()): SkinemaPlayback {
        val p = open(want)
        deck.opened(durationMs = 60_000)
        time.runCurrent()
        return p
    }

    /** A player that plays on the test's clock, laps and ends as skinema does, and lands a seek after [landing]. */
    private inner class FakeDeck(private var current: PlaybackSource, val want: PlaybackWant, private val holding: Boolean = false) : Deck {
        private val changes = MutableStateFlow(0L)
        private var at = 0L
        private var since = 0L
        private var loop = want.loop
        private var paused = want.paused
        override var rate = want.rate
            private set

        /** What it was told since it was opened, but for the moves. */
        val told = CopyOnWriteArrayList<String>()
        private var switching: PlaybackSource? = null
        private var landsAt: Long? = null
        private var raw: VideoPlayer.State = VideoPlayer.State.Opening
        var landing = 0L
        var asked = 0
        var soughtMs = -1L
        var closed = false
        override val source get() = current
        override var sourceFailure: Throwable? = null
        override var durationNanos: Long? = null
        override var seekable = true
        override var silent = false
        override var revives = false
        override var tags = emptyMap<String, String>()
        override val coverArt: ByteArray? = null
        override val changeCount get() = changes.value

        override val state: VideoPlayer.State
            get() {
                settle()
                return raw
            }

        fun set(state: VideoPlayer.State) {
            raw = state
            changes.value++
        }

        fun opened(durationMs: Long?, tags: Map<String, String> = emptyMap(), at: Long = 0) {
            durationNanos = durationMs?.times(1_000_000)
            this.tags = tags
            this.at = at * 1_000_000
            since = now
            set(if (paused) VideoPlayer.State.Paused else VideoPlayer.State.Playing)
        }

        /** The sound stands for [ms] and says nothing of it. */
        fun stall(ms: Long) {
            since += ms * 1_000_000
        }

        fun switched(durationMs: Long) {
            current = requireNotNull(switching)
            switching = null
            opened(durationMs)
        }

        fun refuse(cause: Throwable) {
            sourceFailure = cause
            changes.value++
        }

        private fun played() = if (raw == VideoPlayer.State.Playing) at + ((now - since) * rate.toDouble()).toLong() else at

        /** What time alone does to a player: a seek lands, a lap turns, the end comes. */
        private fun settle() {
            landsAt?.takeIf { now >= it }?.let {
                landsAt = null
                since = it
                if (switching != null) at = 0
                switching = null
                set(if (paused) VideoPlayer.State.Paused else VideoPlayer.State.Playing)
            }
            val end = durationNanos ?: return
            if (raw != VideoPlayer.State.Playing || played() < end) return
            if (loop) {
                at = played() - end
                since = now
            } else {
                at = end
                set(VideoPlayer.State.Ended)
            }
        }

        override fun positionNanos(): Long {
            asked++
            settle()
            return played()
        }

        override fun resume() {
            told += "resume"
            paused = false
            if (raw != VideoPlayer.State.Paused) return
            since = now
            set(VideoPlayer.State.Playing)
        }

        override fun pause() {
            told += "pause"
            paused = true
            if (raw == VideoPlayer.State.Opening) return
            at = played()
            set(VideoPlayer.State.Paused)
        }

        override fun seek(nanos: Long) {
            soughtMs = nanos / 1_000_000
            // As skinema does with sound alone: the end it had is read before the seek has reached the sound.
            if (raw == VideoPlayer.State.Ended && !revives || raw == VideoPlayer.State.Opening) return
            at = nanos
            // Sound alone has no landing to wait for, and nothing of its state changes.
            if (raw == VideoPlayer.State.Playing && landing == 0L) {
                since = now
                return
            }
            landsAt = now + landing * 1_000_000
            set(VideoPlayer.State.Seeking)
        }

        override fun setVolume(volume: Float) {
            told += "volume $volume"
        }

        override fun setRate(rate: Float) {
            told += "rate $rate"
            at = played()
            since = now
            this.rate = rate
        }

        override fun setLoop(loop: Boolean) {
            told += "loop $loop"
            this.loop = loop
        }

        override fun setSource(source: PlaybackSource) {
            switching = source
            // The same file is there soon after it is asked for. Until then the player stands where it was.
            if (source == current) landsAt = now + SWITCH_MS * 1_000_000
        }

        override suspend fun awaitChange(since: Long, timeoutNanos: Long) {
            if (holding) return runInterruptible { while (changes.value == since) Thread.sleep(2) }
            // Skinema notes the landing and the end itself. Here they are looked for as often as it would.
            var left = timeoutNanos / 1_000_000
            while (left > 0) {
                val step = minOf(left, 50L)
                if (withTimeoutOrNull(step) { changes.first { it != since } } != null) return
                settle()
                left -= step
            }
        }

        override fun close() {
            closed = true
            raw = VideoPlayer.State.Closed
        }
    }

    private companion object {
        /** How long the player takes to have the same file again. */
        const val SWITCH_MS = 40L
    }
}

package dev.hivens.skinema.playback

import dev.hivens.playback.api.Picture
import dev.hivens.playback.api.Playback
import dev.hivens.playback.api.PlaybackPhase
import dev.hivens.playback.api.PlaybackSource
import dev.hivens.playback.api.PlaybackState
import dev.hivens.playback.api.PlaybackWant
import dev.hivens.playback.api.Playhead
import dev.hivens.skinema.player.VideoPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.slf4j.LoggerFactory
import kotlin.math.abs

/**
 * One playback over a skinema player, which is kept from one source to the next where it takes both.
 *
 * A player is opened on a thread of [dispatcher] and never on the caller's, since its stream is asked of the sound server,
 * which may take seconds to answer. What is asked for meanwhile is kept and done to the player as it comes, and one that
 * comes to a playback that has closed or gone on to another source is closed before it is followed.
 *
 * Nothing polls: [watch] sleeps until the player has something new or a lap is due, and publishes only what changed. The
 * position is asked for then and seldom otherwise, since the question goes to the sound server.
 */
internal class SkinemaPlayback(
    source: PlaybackSource,
    want: PlaybackWant,
    private val decks: Decks,
    dispatcher: CoroutineDispatcher,
    private val clock: () -> Long,
) : Playback {

    private val published = MutableStateFlow(PlaybackState(source, playhead = Playhead(rate = want.rate)))
    override val state: StateFlow<PlaybackState> = published.asStateFlow()

    /** Guards the fields below and every write of [published]. Nothing is waited for under it. */
    private val lock = Any()

    /** What the next player starts as: kept up with every call, since a refused source is given a new player. */
    private var want = want
    private var wanted = source
    private var deck: Deck? = null

    /** The player on its way, or null while none is. One of its own for each, so a late one is told from the one awaited. */
    private var opening: Any? = null

    /** Follows [deck]. One of its own for each, since the wait inside it holds a thread and ends only when cancelled. */
    private var watching: Job? = null
    private var refusal: Throwable? = null

    /** A position asked for and not yet reached. */
    private var target: Long? = null

    /** Whether the source that is loaded was asked for again, so its end may still be the end of the time before. */
    private var restarting = false

    /** Whether a switch is under way or has just landed, and what it landed on is not looked at yet. */
    private var switched = false
    private var checked = 0L

    /** How long after [checked] the position is asked for again. */
    private var checkAfter = CHECK_SOON_NANOS
    private var coverBytes: ByteArray? = null
    private var closed = false

    private val scope = CoroutineScope(SupervisorJob() + dispatcher)

    /** One at a time, so whoever makes the players makes the last one last. */
    private val openings = dispatcher.limitedParallelism(1)

    init {
        synchronized(lock) {
            renew()
            if (want.startMs > 0L) head(want.startMs)
        }
    }

    override fun play() = synchronized(lock) {
        want = want.copy(paused = false)
        val deck = deck ?: return@synchronized
        if (published.value.phase == PlaybackPhase.Ended) {
            if (!deck.revives) return@synchronized restart(deck)
            move(deck, 0L)
        }
        deck.resume()
    }

    override fun pause() = synchronized(lock) {
        if (deck?.seekable == false) return@synchronized
        want = want.copy(paused = true)
        deck?.pause() ?: Unit
    }

    override fun seek(positionMs: Long) = synchronized(lock) {
        val held = positionMs.coerceAtLeast(0L).let { ms -> published.value.durationMs?.let(ms::coerceAtMost) ?: ms }
        val deck = deck
        when {
            deck == null -> if (opening != null) head(held) else Unit
            !deck.seekable -> Unit
            published.value.phase == PlaybackPhase.Ended && !deck.revives -> {
                // A player with sound alone is not brought back from its end by a seek, so a new one stands there, paused.
                want = want.copy(paused = true)
                renew()
                head(held)
            }
            else -> move(deck, held)
        }
    }

    override fun setVolume(volume: Float) = synchronized(lock) {
        want = want.copy(volume = volume.coerceIn(0f, 1f))
        deck?.setVolume(want.volume) ?: Unit
    }

    override fun setLoop(loop: Boolean) = synchronized(lock) {
        want = want.copy(loop = loop)
        deck?.setLoop(loop) ?: Unit
    }

    override fun setRate(rate: Float) = synchronized(lock) {
        want = want.copy(rate = rate.coerceIn(Playback.RATES))
        val now = clock()
        val head = published.value.playhead
        // Worked out at the speed it had until now.
        published.value = published.value.copy(playhead = head.copy(positionMs = head.at(now), atNanos = now, rate = want.rate))
        checkAfter = CHECK_SOON_NANOS
        deck?.let {
            it.setRate(want.rate)
            follow(it)
        } ?: Unit
    }

    override fun load(source: PlaybackSource) = synchronized(lock) {
        if (closed) return@synchronized
        wanted = source
        target = null
        coverBytes = null
        val deck = deck
        published.value = PlaybackState(source, playhead = Playhead(atNanos = clock(), rate = want.rate, jump = published.value.playhead.jump + 1))
        when {
            deck == null || deck.state is VideoPlayer.State.Failed -> renew()
            deck.source == source -> restart(deck)
            else -> {
                switched = true
                deck.setSource(source)
            }
        }
    }

    override fun close() {
        synchronized(lock) {
            if (closed) return
            closed = true
            opening = null
            deck?.close()
            deck = null
        }
        scope.cancel()
    }

    /** Under [lock]. The position is shown at once, and confirmed when the player gets there. One on its way goes there as it comes. */
    private fun head(positionMs: Long) {
        target = positionMs
        val head = published.value.playhead
        published.value = published.value.copy(playhead = head.copy(positionMs = positionMs, atNanos = clock(), jump = head.jump + 1))
    }

    /** Under [lock]. */
    private fun move(deck: Deck, positionMs: Long) {
        deck.seek(positionMs * NANOS_PER_MS)
        head(positionMs)
        // A player with sound alone moves without saying so, and the wait under way is as long as the old place asked for.
        follow(deck)
    }

    /**
     * Under [lock]. The source from its start, by switching to it again: a seek does not bring a player with sound alone
     * back from its end.
     */
    private fun restart(deck: Deck) {
        val now = published.value
        published.value = now.copy(phase = PlaybackPhase.Opening, playhead = Playhead(atNanos = clock(), rate = want.rate, jump = now.playhead.jump + 1))
        target = 0L
        restarting = true
        switched = true
        deck.setSource(wanted)
    }

    /** Under [lock]. Sends for a new player for [wanted], where there is none or the one there refused it. */
    private fun renew() {
        deck?.close()
        deck = null
        watching?.cancel()
        refusal = null
        target = null
        restarting = false
        switched = false
        published.value = published.value.copy(phase = PlaybackPhase.Opening, failure = null)
        val awaited = Any()
        opening = awaited
        val _ = scope.launch(openings) { open(awaited) }
    }

    /** Waits for the player outside of [lock], so that nothing asked for meanwhile waits with it. */
    private fun open(awaited: Any) {
        val (source, asked) = synchronized(lock) { if (opening === awaited) wanted to want else return }
        val opened = try {
            Result.success(decks.open(source, asked))
        } catch (e: Exception) {
            Result.failure(e)
        } catch (e: LinkageError) {
            // Natives that do not load fail as an Error.
            Result.failure(e)
        }
        synchronized(lock) {
            if (opening !== awaited) return opened.getOrNull()?.close() ?: Unit
            opening = null
            opened.onSuccess { came(it, asked) }.onFailure(::fail)
        }
    }

    /** Under [lock]. [deck] was opened as [asked], and is told what has changed since. */
    private fun came(deck: Deck, asked: PlaybackWant) {
        this.deck = deck
        when {
            want.paused == asked.paused -> Unit
            want.paused -> deck.pause()
            else -> deck.resume()
        }
        if (want.volume != asked.volume) deck.setVolume(want.volume)
        if (want.loop != asked.loop) deck.setLoop(want.loop)
        if (want.rate != asked.rate) deck.setRate(want.rate)
        target?.let {
            deck.seek(it * NANOS_PER_MS)
            // It has the whole time to get there from now on.
            published.value = published.value.let { now -> now.copy(playhead = now.playhead.copy(atNanos = clock())) }
        }
        follow(deck)
    }

    /** Under [lock]. Watches [deck] from now on, with a wait worked out anew. */
    private fun follow(deck: Deck) {
        watching?.cancel()
        watching = scope.launch { watch(deck) }
    }

    /** Under [lock]. */
    private fun fail(cause: Throwable) {
        log.warn("Could not play {}", wanted, cause)
        val head = published.value.playhead
        published.value = published.value.copy(phase = PlaybackPhase.Failed, failure = cause, playhead = head.copy(running = false))
    }

    private suspend fun watch(deck: Deck) {
        while (currentCoroutineContext().isActive) {
            // Counted before looking, so a change made while looking ends the wait at once.
            val seen = deck.changeCount
            val wait = synchronized(lock) {
                if (this.deck !== deck) return
                look(deck)
                if (this.deck !== deck) return
                waitNanos()
            }
            deck.awaitChange(seen, wait)
        }
    }

    /** Under [lock]. Publishes what the player says now. */
    private fun look(deck: Deck) {
        val state = deck.state
        val refused = deck.sourceFailure
        if (refused != null && refused !== refusal) {
            refusal = refused
            // Often only another shape, which a player of its own takes. That one also says why, where none does.
            log.debug("The player refused {}, opening another", wanted, refused)
            return renew()
        }
        // Still on the source before, while the switch is on its way.
        if (deck.source != wanted) return
        if (restarting && state != VideoPlayer.State.Opening) {
            val left = state == VideoPlayer.State.Ended || deck.positionNanos() / NANOS_PER_MS > JUMP_MS
            if (left && clock() - published.value.playhead.atNanos < SETTLE_NANOS) return
            restarting = false
        }
        if (switched && state != VideoPlayer.State.Opening) {
            switched = false
            // A player with sound alone takes a file it cannot open, and is silent and at its end a moment later.
            if (deck.silent) return renew()
        }
        if (state is VideoPlayer.State.Failed) return fail(state.cause)
        val before = published.value
        val phase = when (state) {
            VideoPlayer.State.Opening -> PlaybackPhase.Opening
            // On its way to a position. Whoever draws a pause button keeps it.
            VideoPlayer.State.Seeking -> if (before.phase == PlaybackPhase.Ended) PlaybackPhase.Playing else before.phase
            VideoPlayer.State.Playing -> PlaybackPhase.Playing
            VideoPlayer.State.Paused -> PlaybackPhase.Paused
            VideoPlayer.State.Ended -> PlaybackPhase.Ended
            is VideoPlayer.State.Failed, VideoPlayer.State.Closed -> return
        }
        val opened = phase != PlaybackPhase.Opening
        val cover = deck.coverArt
        val picture = if (cover === coverBytes) before.cover else cover?.let(::Picture)
        coverBytes = cover
        published.value = before.copy(
            phase = phase,
            playhead = playhead(deck, state, before),
            durationMs = if (opened) deck.durationNanos?.div(NANOS_PER_MS) else before.durationMs,
            live = opened && !deck.seekable,
            tags = if (opened) deck.tags else before.tags,
            cover = picture,
            failure = null,
        )
    }

    private fun playhead(deck: Deck, state: VideoPlayer.State, before: PlaybackState): Playhead {
        val head = before.playhead
        val now = clock()
        if (state == VideoPlayer.State.Opening || state == VideoPlayer.State.Seeking) {
            return if (head.running) head.copy(positionMs = target ?: head.at(now), atNanos = now, running = false) else head
        }
        val running = state == VideoPlayer.State.Playing
        val rate = deck.rate
        if (running == head.running && rate == head.rate && target == null && now - checked < checkAfter && !lapDue(before, now)) return head
        checked = now
        val position = deck.positionNanos() / NANOS_PER_MS
        val asked = target != null
        val off = abs(position - head.at(now))
        // A player told to move can still read as it was before it has begun to. An end is an end wherever it was going.
        if (asked && off > JUMP_MS && state != VideoPlayer.State.Ended && now - head.atNanos < SETTLE_NANOS) return head
        target = null
        // The sound begins later than the player says, and stops for a moment on a busy machine, so what was worked out runs
        // ahead of it. Looked at soon after anything of the kind, and ever less often while it holds.
        val holds = running == head.running && rate == head.rate && !asked && off < DRIFT_MS
        checkAfter = if (holds) (checkAfter * 2).coerceAtMost(CHECK_NANOS) else CHECK_SOON_NANOS
        if (running == head.running && rate == head.rate && off < DRIFT_MS) return head
        val jumped = !asked && off > JUMP_MS && state != VideoPlayer.State.Ended
        return head.copy(positionMs = position, atNanos = now, running = running, rate = rate, jump = if (jumped) head.jump + 1 else head.jump)
    }

    private fun lapDue(state: PlaybackState, now: Long): Boolean =
        state.durationMs?.let { state.playhead.running && state.playhead.at(now) >= it } ?: false

    /** Under [lock]. Until the lap ends, which changes no state, or until the position is worth checking again. */
    private fun waitNanos(): Long {
        val now = published.value
        if (target != null) return SETTLE_STEP_NANOS
        if (!now.playhead.running) return IDLE_NANOS
        val left = now.durationMs?.let { ((it - now.playhead.at(clock())) * NANOS_PER_MS / now.playhead.rate.toDouble()).toLong() } ?: CHECK_NANOS
        return (left + LAP_MARGIN_NANOS).coerceAtMost(checked + checkAfter - clock()).coerceAtLeast(LAP_MARGIN_NANOS)
    }

    private companion object {
        val log = LoggerFactory.getLogger(SkinemaPlayback::class.java)
        const val NANOS_PER_MS = 1_000_000L

        /** The two clocks part by parts in a million, and what this is for is a sound that stood for a moment. */
        const val CHECK_NANOS = 5_000L * NANOS_PER_MS
        const val CHECK_SOON_NANOS = 250L * NANOS_PER_MS
        const val IDLE_NANOS = 60_000L * NANOS_PER_MS
        const val LAP_MARGIN_NANOS = 50L * NANOS_PER_MS
        const val SETTLE_NANOS = 2_000L * NANOS_PER_MS
        const val SETTLE_STEP_NANOS = 100L * NANOS_PER_MS

        /** Under this a check moves nothing, so a scrubber does not twitch. */
        const val DRIFT_MS = 40L

        /** Over this the position did not get there by playing. */
        const val JUMP_MS = 500L
    }
}

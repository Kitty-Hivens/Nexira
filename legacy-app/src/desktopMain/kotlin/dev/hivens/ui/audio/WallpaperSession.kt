package dev.hivens.ui.audio

import dev.hivens.skinema.player.VideoPlayer
import dev.hivens.ui.widgets.services.MusicPlayerService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.slf4j.LoggerFactory
import java.nio.file.Path
import kotlin.time.Duration.Companion.milliseconds

/**
 * The wallpaper, as something that plays.
 *
 * A second thing that can answer [MusicPlayerService], so the clip on the wall can
 * be what the player widgets read and drive. It owns no player of its own: the
 * background composes one and hands it over, because the player's lifetime belongs
 * to the settings that built it (the file, whether it sounds, how it decodes) and
 * not to anything here.
 *
 * ## The queue is one entry, and that decides half the surface
 *
 * A wallpaper is one clip. So [queue] is that clip and [queueIndex] is zero, which
 * is what lets a transport print a name and draw a measure without knowing what it
 * is looking at, and every verb that moves between entries does nothing. That is
 * not a stub. It is the same answer [AudioPlayer] already gives at an end its
 * repeat mode does not wrap, so a widget offering skip buttons unconditionally gets
 * controls that are simply inert rather than controls that lie.
 *
 * ## Pause stops the picture, and that is the point
 *
 * Unlinked, a wallpaper is decoration with a soundtrack and its transport touches
 * the loudness alone. Linked, it is a track, and a track put on pause is paused:
 * keeping the animation running over stopped audio is the incoherent half. What it
 * leaves on screen is the last decoded frame, because the frame image is only
 * replaced by a decode, so a player that stops decoding keeps handing over the one
 * it has.
 */
class WallpaperSession(
    private val scope: CoroutineScope,
) : MusicPlayerService {

    private val log = LoggerFactory.getLogger(WallpaperSession::class.java)

    private val _state = MutableStateFlow<PlaybackState>(PlaybackState.Idle)
    override val state: StateFlow<PlaybackState> = _state.asStateFlow()

    private val _volume = MutableStateFlow(1f)
    override val volume: StateFlow<Float> = _volume.asStateFlow()

    private val _track = MutableStateFlow<TrackInfo?>(null)
    override val track: StateFlow<TrackInfo?> = _track.asStateFlow()

    private val _queue = MutableStateFlow<List<Path>>(emptyList())
    override val queue: StateFlow<List<Path>> = _queue.asStateFlow()

    private val _queueIndex = MutableStateFlow(-1)
    override val queueIndex: StateFlow<Int> = _queueIndex.asStateFlow()

    private val _repeat = MutableStateFlow(RepeatMode.One)
    override val repeat: StateFlow<RepeatMode> = _repeat.asStateFlow()

    @Volatile
    private var player: VideoPlayer? = null
    private var pollJob: Job? = null

    /**
     * Held by a hand-over and by every write a poll makes, and a poll writes only
     * while its player is still the attached one.
     *
     * The music player joins its poll before it replaces the player, so no late
     * iteration writes afterwards. A hand-over here is not a suspend call, so it
     * cannot wait, and the poll runs on the app scope's threads: a cancelled one
     * still finished the tag read it was in and wrote the old file's name and cover
     * after the new file had cleared them. Nothing reads them again once set, so
     * the previous wallpaper's title stayed for the whole life of the next.
     */
    private val lock = Any()

    private inline fun ifStillAttached(p: VideoPlayer, write: () -> Unit) {
        synchronized(lock) { if (player === p) write() }
    }

    /**
     * Where a level the transport set goes, so it survives the session.
     *
     * Handed over with the player rather than taken at construction, because the
     * wallpaper's loudness is a background setting and only the composable that
     * renders the background can write one. A hook that lived here permanently
     * would be mutable global state set from a composition, which is the shape
     * this avoids by living exactly as long as the attachment does.
     */
    @Volatile
    private var persistVolume: (Float) -> Unit = {}

    /**
     * Takes the player the background has just opened.
     *
     * Called again for the same wallpaper whenever a setting rebuilds it, which the
     * background does for the file, the sound and the decode policy. Replacing
     * rather than refusing is the whole contract: what arrives is always the live
     * one, and what it replaces is already being closed by its owner.
     */
    fun attach(
        player: VideoPlayer,
        file: Path,
        volume: Float,
        repeat: RepeatMode,
        persistVolume: (Float) -> Unit,
    ) = synchronized(lock) {
        pollJob?.cancel()
        this.player = player
        this.persistVolume = persistVolume
        _volume.value = volume.coerceIn(0f, 1f)
        _repeat.value = repeat
        _queue.value = listOf(file)
        _queueIndex.value = 0
        // Cleared rather than kept: the tags belong to the file, and a rebuild for a
        // different wallpaper would otherwise show the previous one's name until the
        // read landed.
        _track.value = null
        _state.value = PlaybackState.Playing(file, positionMs = 0L, durationMs = 0L)
        pollJob = scope.launch { poll(player, file) }
    }

    /** Gives the player back. The flows keep their last values, which is what a paused wall looks like. */
    fun detach() = synchronized(lock) {
        pollJob?.cancel()
        pollJob = null
        player = null
        persistVolume = {}
        _state.value = PlaybackState.Idle
        _track.value = null
        _queue.value = emptyList()
        _queueIndex.value = -1
    }

    /** What the level is now, when the setting moved rather than the transport. */
    fun reportVolume(level: Float) {
        _volume.value = level.coerceIn(0f, 1f)
    }

    /** What the loop is now, when the setting moved rather than the transport. */
    fun reportRepeat(mode: RepeatMode) {
        _repeat.value = mode
    }

    /**
     * The same rate the music player reads itself at, because the two are read by
     * one media session and a second cadence would make a jump mean different
     * things depending on which was playing.
     */
    private suspend fun poll(player: VideoPlayer, file: Path) {
        // This coroutine's own liveness, not the scope's. Cancelling the poll job
        // leaves the scope active, so asking the scope would make the loop rely on
        // delay throwing to stop, which is true today and a trap for whoever moves
        // the delay.
        while (currentCoroutineContext().isActive) {
            val st = player.state.toEngineState()
            val mapped = mapPlaybackState(
                file    = file,
                st      = st,
                // A wallpaper is playing from the moment it opens: nobody presses
                // play on it, so the distinction this flag draws for the music
                // player -- opened but never started -- has no wallpaper it fits.
                started = true,
                posMs   = player.positionNanos() / 1_000_000L,
                durMs   = (player.durationNanos ?: 0L) / 1_000_000L,
            )
            ifStillAttached(player) { _state.value = mapped }
            if (_track.value == null && st != EngineState.Opening) readMetadata(player, file)
            if (st is EngineState.Failed) {
                log.warn("Wallpaper playback failed for {}", file, st.cause)
                return
            }
            delay(AudioPlayer.POLL_INTERVAL_MS.milliseconds)
        }
    }

    /** Once per file, as soon as the player is past Opening, for the reason the music player gives. */
    private fun readMetadata(player: VideoPlayer, file: Path) {
        val artwork = player.coverArt?.let { runCatching { decodeArtwork(it) }.getOrNull() }
        val info = trackInfoFrom(player.tags, file, artwork)
        ifStillAttached(player) { _track.value = info }
    }

    // ── Transport ────────────────────────────────────────────────────────

    override fun play() {
        player?.resume()
    }

    override fun pause() {
        player?.pause()
    }

    /**
     * Back to the start, not playing. A wallpaper has nothing to release the way a
     * finished track does, so what stop can honestly mean here is the first frame
     * and a stopped clock.
     */
    override fun stop() {
        val p = player ?: return
        // The keyframe at or before zero IS zero, so this lands in the same place
        // either way and skips the decode-forward run.
        p.seek(0L, exact = false)
        p.pause()
    }

    /**
     * Where the clip goes, on the frame asked for.
     *
     * Exact since skinema 0.10.0, and inexact for a year before it, which is worth
     * keeping because the reason was real and the measurement is the only record of
     * it. An exact landing used to kill a wallpaper decoding on the GPU: the decoder
     * downloads the landing frame to system memory, that download fails
     * intermittently, and the library ended the player on it, so the wallpaper went
     * blank for the rest of the session.
     *
     * Measured then on 720p60 H.264 over VAAPI. An exact seek died somewhere between
     * the third press and the hundredth, at an unhurried pace rather than only under
     * a storm, so a minute of dragging was enough to reach it. The same seeks asked
     * inexactly ran 1920 times without a single failure, and the file decoded in
     * software ran clean as well. A reference player doing the same GPU decode and
     * the same frame download, on this machine and this driver, did not fail either,
     * so the driver was never what refused.
     *
     * 0.10.0 answers it where it belonged all along. A refused download costs that
     * one picture, the player commits no frame for it and keeps what is on screen,
     * three refusals in a row drop the session to the CPU in place, and the release
     * notes name this workaround as no longer needed. What the workaround cost was a
     * landing up to a keyframe interval early on every press.
     *
     * Every player widget and the media session reach the wallpaper through here, so
     * this one call is all of them.
     */
    override fun seek(positionMs: Long) {
        val p = player ?: return
        val wanted = positionMs.coerceAtLeast(0L) * 1_000_000L
        val duration = p.durationNanos
        p.seek(if (duration != null && duration > 0L) wanted.coerceAtMost(duration) else wanted, exact = true)
    }

    override fun setVolume(level: Float) {
        val clamped = level.coerceIn(0f, 1f)
        _volume.value = clamped
        player?.setVolume(clamped)
        persistVolume(clamped)
    }

    /**
     * Turns the lap or lets it end, which is the wallpaper's own loop under another
     * name. [RepeatMode.Queue] has no queue to go round, so it reads as [RepeatMode.One]
     * the way it already does for a music queue of one.
     */
    override fun setRepeat(mode: RepeatMode) {
        _repeat.value = mode
        player?.loop = mode != RepeatMode.Off
    }

    // ── The queue, which is one entry ────────────────────────────────────
    //
    // Inert rather than absent. A widget offers these unconditionally and gets
    // controls that do nothing at an edge, which is what its own skip buttons
    // already do at the end of a music queue that does not wrap. Making them throw,
    // or hiding them, would mean every player widget learning which kind of thing
    // it is pointed at, and the whole reason the contract is one interface is that
    // it does not have to.
    //
    // What a wallpaper IS playing is the background's to decide, and the way to
    // change it is to pick another one.

    override fun open(files: List<Path>) = Unit

    override fun enqueue(files: List<Path>) = Unit

    override fun playAt(index: Int) = Unit

    override fun skipToNext() = Unit

    override fun skipToPrevious() = Unit

    override fun removeAt(index: Int) = Unit
}

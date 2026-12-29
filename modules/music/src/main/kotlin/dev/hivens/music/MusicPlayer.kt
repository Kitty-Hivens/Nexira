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
import dev.hivens.player.api.ChannelPlayer
import dev.hivens.player.api.NowPlaying
import dev.hivens.player.api.PlayerAbility
import dev.hivens.player.api.PlayerCommand
import dev.hivens.player.api.PlayerStatus
import dev.hivens.player.api.RepeatMode
import dev.hivens.player.api.Track
import dev.hivens.player.api.fileTrack
import dev.hivens.player.api.tagged
import dev.hivens.services.SettingsStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.util.concurrent.atomic.AtomicLong
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * The person's files, one after another.
 *
 * A file is open only while there is something to hear or to move: a queue from the last start is shown by its file names
 * and opens nothing until it is played, and a queue that has ended gives the sound stream back.
 */
internal class MusicPlayer(
    private val engine: PlaybackEngine?,
    private val settings: SettingsStore<MusicSettings>?,
    private val streamName: () -> String?,
    private val scope: CoroutineScope,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val coverOf: suspend (file: Path, durationMs: Long) -> Picture? = { file, durationMs -> frameCover(file, durationMs) },
    private val exists: (Path) -> Boolean = Files::isRegularFile,
) : ChannelPlayer {

    override val claim = ChannelClaim()
    override val opensFiles: Boolean get() = true

    private val shown = MutableStateFlow(NowPlaying())
    override val now: StateFlow<NowPlaying> = shown.asStateFlow()

    /** Guards every field below and every write of [shown]. */
    private val lock = Any()

    private var queue: List<Track> = emptyList()
    private var index = -1
    private var repeat = RepeatMode.Off
    private var volume = 1f

    private var playback: Playback? = null
    private var following: Job? = null

    /** Whether the loaded entry was started. One that was not is ready, where one that was is paused. */
    private var started = false

    /** Whether play was asked for and the engine has not said it plays. A play button does not come back for that moment. */
    private var starting = false
    private var giveUp: Job? = null

    /** Whether the last press was a pause. The phase does not show it until the file is open, and the next press is a play. */
    private var stands = false

    /** The loaded entry with its tags, and its length, kept after its file is closed. */
    private var read: Pair<Track, Long?>? = null

    /** The id of the last entry a cover was made for, since its file carries none, and the cover once there is one. */
    private var made: Pair<String, Picture?>? = null
    private var making: Job? = null

    /** Added to the jumps of [playback], so another file is a jump though its own count starts over. */
    private var jumps = 0
    private var saving: Job? = null

    init {
        settings?.value?.value?.let { saved ->
            volume = saved.volume.coerceIn(0f, 1f)
            repeat = saved.repeat
            show()
            if (saved.queue.isNotEmpty()) {
                val _ = scope.launch(io) { restore(saved) }
            }
        }
    }

    override fun run(command: PlayerCommand) = synchronized(lock) {
        when (command) {
            PlayerCommand.Play -> play()
            PlayerCommand.Pause -> pause()
            PlayerCommand.Toggle -> if (sounding) pause() else play()
            PlayerCommand.Stop -> stop()
            PlayerCommand.Next -> nextQueueIndex(queue.size, index, repeat)?.let { load(it, play = goesOn) } ?: Unit
            PlayerCommand.Previous -> previousQueueIndex(queue.size, index, repeat)?.let { load(it, play = goesOn) } ?: Unit
            is PlayerCommand.SeekTo -> if (command.track == null || command.track == queue.getOrNull(index)?.id) seek(command.positionMs) else Unit
            is PlayerCommand.SeekBy -> seek(shown.value.playhead.at(System.nanoTime()) + command.offsetMs)
            is PlayerCommand.SetVolume -> setVolume(command.volume)
            is PlayerCommand.SetRepeat -> setRepeat(command.mode)
            is PlayerCommand.PlayAt -> if (command.index in queue.indices) load(command.index, play = true) else Unit
            is PlayerCommand.RemoveAt -> remove(command.index)
            is PlayerCommand.Open -> open(command.files)
            is PlayerCommand.Enqueue -> enqueue(command.files)
        }
    }

    override fun hold(held: Boolean) = synchronized(lock) {
        if (!held) pause()
    }

    private val sounding: Boolean get() = shown.value.status == PlayerStatus.Playing

    /** Whether a step to another entry plays it. From one that could not be played as well, since it was asked to. */
    private val goesOn: Boolean get() = sounding || shown.value.status == PlayerStatus.Failed

    private fun pause() {
        starting = false
        stands = true
        playback?.pause()
        show()
    }

    private fun play() {
        if (index < 0) return
        claim.take()
        started = true
        stands = false
        start()
        val open = playback
        when {
            open == null -> openLoaded(paused = false)
            else -> {
                if (open.state.value.phase == PlaybackPhase.Failed) open.load(loadedSource())
                open.play()
            }
        }
        show()
    }

    /** A play is on its way, for as long as [STARTS_WITHIN]. The system may refuse it without a word, a phone in a call does. */
    private fun start() {
        starting = true
        giveUp?.cancel()
        giveUp = scope.launch {
            delay(STARTS_WITHIN)
            synchronized(lock) {
                if (!starting) return@synchronized
                starting = false
                show()
            }
        }
    }

    private fun stop() {
        release()
        if (index >= 0) claim.standBy()
        show()
    }

    private fun seek(positionMs: Long) {
        if (index < 0) return
        if (playback == null) openLoaded(paused = true)
        playback?.seek(positionMs)
        show()
    }

    private fun setVolume(level: Float) {
        volume = level.coerceIn(0f, 1f)
        playback?.setVolume(volume)
        show()
        // A slider says this at every step of a drag, and one write once the hand stops is enough.
        saving?.cancel()
        saving = scope.launch {
            delay(VOLUME_SETTLES)
            settings?.update { it.copy(volume = volume) }
        }
    }

    private fun setRepeat(mode: RepeatMode) {
        repeat = mode
        playback?.setLoop(mode == RepeatMode.One)
        show()
        save()
    }

    private fun open(files: List<Path>) {
        if (files.isEmpty()) return
        val play = sounding
        queue = files.map(::entry)
        claim.take()
        load(0, play)
    }

    private fun enqueue(files: List<Path>) {
        if (files.isEmpty()) return
        val first = queue.size
        queue = queue + files.map(::entry)
        if (index < 0) {
            claim.standBy()
            load(first, play = false)
        } else {
            show()
            save()
        }
    }

    private fun remove(at: Int) {
        val edit = removeFromQueue(queue, index, at) ?: return
        val play = sounding
        queue = edit.queue
        when {
            edit.queue.isEmpty() -> {
                release()
                index = -1
                read = null
                claim.drop()
                show()
                save()
            }
            edit.reload -> load(edit.index, play)
            else -> {
                index = edit.index
                show()
                save()
            }
        }
    }

    /** Loads the entry [at], in the player that is open where one is. */
    private fun load(at: Int, play: Boolean) {
        index = at
        started = play
        stands = !play
        if (play) start() else starting = false
        read = null
        making?.cancel()
        if (play) claim.take()
        val open = playback
        if (open == null) {
            openLoaded(paused = !play)
        } else {
            if (!play) open.pause()
            open.load(loadedSource())
            if (play) open.play()
        }
        show()
        save()
    }

    private fun openLoaded(paused: Boolean) {
        val opened = engine?.open(loadedSource(), PlaybackWant(paused, volume, loop = repeat == RepeatMode.One, name = streamName())) ?: return
        jumps = shown.value.playhead.jump + 1
        playback = opened
        following = scope.launch { opened.state.collect { changed(opened) } }
    }

    /** Gives the sound stream back. What is loaded stays loaded, at its start. */
    private fun release() {
        following?.cancel()
        playback?.close()
        playback = null
        started = false
        starting = false
        jumps = shown.value.playhead.jump + 1
    }

    private fun changed(from: Playback) = synchronized(lock) {
        if (playback !== from) return@synchronized
        // Read here and not taken from the collector, which may still hold the end of a file that was left since.
        if (from.state.value.phase == PlaybackPhase.Ended) ended(from) else show()
    }

    private fun ended(from: Playback) {
        val next = nextQueueIndex(queue.size, index, repeat)
        when {
            // Asked for so late in the file that its end came first.
            next == index -> from.play()
            next != null -> load(next, play = true)
            else -> {
                release()
                // Whoever had the channel before has it back, as after a stop.
                claim.standBy()
                show()
            }
        }
    }

    private fun show() {
        val entry = queue.getOrNull(index)
        val state = playback?.state?.value
        if (state?.phase == PlaybackPhase.Playing) starting = false
        if (entry != null && state != null && state.source == loadedSource() && state.tags.isNotEmpty()) {
            read = entry.tagged(state.tags, state.cover ?: made?.takeIf { it.first == entry.id }?.second) to state.durationMs
            if (state.cover == null) makeCover(entry, state.durationMs)
        }
        val known = read?.takeIf { it.first.id == entry?.id }
        val duration = state?.durationMs ?: known?.second
        shown.value = NowPlaying(
            status = statusOf(state),
            track = known?.first ?: entry,
            playhead = state?.playhead?.let { it.copy(jump = jumps + it.jump) } ?: Playhead(jump = jumps),
            durationMs = duration,
            volume = volume,
            queue = queue,
            index = index,
            repeat = repeat,
            can = abilities(state, duration),
        )
    }

    /** Asked once for an entry, and not for a source without a length, which cannot be looked into. */
    private fun makeCover(entry: Track, durationMs: Long?) {
        if (durationMs == null || made?.first == entry.id) return
        made = entry.id to null
        making = scope.launch(io) {
            val cover = coverOf(requireNotNull(entry.file), durationMs) ?: return@launch
            synchronized(lock) {
                if (made?.first != entry.id) return@synchronized
                made = entry.id to cover
                read = read?.let { (track, length) -> (if (track.id == entry.id) track.copy(picture = cover) else track) to length }
                show()
            }
        }
    }

    private fun statusOf(state: PlaybackState?): PlayerStatus = when {
        index < 0 -> PlayerStatus.Empty
        // Without an engine a press of play has nothing to open, and a file that cannot be played says so.
        state == null -> if (started) PlayerStatus.Failed else PlayerStatus.Ready
        state.phase == PlaybackPhase.Failed -> PlayerStatus.Failed
        !started -> PlayerStatus.Ready
        state.phase == PlaybackPhase.Paused && !starting -> PlayerStatus.Paused
        state.phase == PlaybackPhase.Opening && stands -> PlayerStatus.Paused
        // Opening and between two files as well: a pause button does not turn into a play button for that.
        else -> PlayerStatus.Playing
    }

    private fun abilities(state: PlaybackState?, durationMs: Long?): Set<PlayerAbility> = buildSet {
        if (index < 0) return@buildSet
        add(PlayerAbility.EditQueue)
        add(PlayerAbility.Repeat)
        if (state?.live != true) add(PlayerAbility.Pause)
        if (state?.live != true && durationMs != null) add(PlayerAbility.Seek)
        if (queue.size > 1 && nextQueueIndex(queue.size, index, repeat) != null) add(PlayerAbility.Next)
        if (queue.size > 1 && previousQueueIndex(queue.size, index, repeat) != null) add(PlayerAbility.Previous)
    }

    private fun save() {
        val files = queue.map { it.file.toString() }
        val at = index
        val mode = repeat
        settings?.update { it.copy(queue = files, index = at, repeat = mode) }
    }

    private fun restore(saved: MusicSettings) {
        val kept = saved.queue.withIndex().mapNotNull { (at, text) ->
            runCatching { Paths.get(text) }.getOrNull()?.takeIf(exists)?.let { at to entry(it) }
        }
        synchronized(lock) {
            // The person was quicker, and what they opened is theirs.
            if (kept.isEmpty() || index >= 0) return
            queue = kept.map { it.second }
            index = kept.indexOfFirst { it.first == saved.index }.takeIf { it >= 0 } ?: saved.index.coerceIn(0, kept.lastIndex)
            claim.standBy()
            show()
        }
    }

    private fun loadedSource() = PlaybackSource.File(requireNotNull(queue[index].file))

    private fun entry(file: Path) = fileTrack("music-${ids.incrementAndGet()}", file)

    private companion object {
        val VOLUME_SETTLES = 500.milliseconds

        /** How long a play is shown as playing before the engine says so. */
        val STARTS_WITHIN = 3.seconds
        val ids = AtomicLong()
    }
}

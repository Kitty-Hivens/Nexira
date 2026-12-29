package dev.hivens.media.session

import dev.hivens.libsound.LoopMode
import dev.hivens.libsound.MediaSession
import dev.hivens.libsound.PlaybackState
import dev.hivens.libsound.SessionCommand
import dev.hivens.libsound.SessionState
import dev.hivens.libsound.TrackMetadata
import dev.hivens.playback.api.Picture
import dev.hivens.player.api.NowPlaying
import dev.hivens.player.api.PlayerAbility
import dev.hivens.player.api.PlayerCommand
import dev.hivens.player.api.PlayerStatus
import dev.hivens.player.api.RepeatMode
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext
import org.slf4j.LoggerFactory
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * Keeps a session of [open] on what plays, and hands what is pressed there to [run].
 *
 * There is a session from the first moment something plays until nothing of it is loaded. A queue that is only remembered
 * from the last start shows in the launcher and not in the desktop's controls.
 */
internal class Published(
    private val open: () -> MediaSession?,
    private val coverUrl: (Picture) -> String?,
    private val run: (PlayerCommand) -> Unit,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val clock: () -> Long = System::nanoTime,
) {
    private var session: MediaSession? = null

    /** Whether this desktop has no sessions, which is asked once. */
    private var refused = false
    private var last: NowPlaying? = null
    private var played: Set<String> = emptySet()
    private var cover: Pair<Picture, String?>? = null

    suspend fun follow(now: StateFlow<NowPlaying>) {
        try {
            now.collectLatest { playing ->
                // A slider says this at every step of a drag. Where the hand stopped is what the desktop is told.
                if (last?.let { playing == it.copy(volume = playing.volume) } == true) delay(VOLUME_SETTLES)
                withContext(io) { show(playing) }
                // The desktop reads the position off what was last said, and works out nothing of its own.
                while (playing.playhead.running && session != null) {
                    delay(POSITION_SAID)
                    withContext(io) { session?.publish(stateOf(playing)) }
                }
            }
        } finally {
            withContext(NonCancellable + io) { leave() }
        }
    }

    private fun show(playing: NowPlaying) {
        if (playing.status == PlayerStatus.Playing) played = playing.queue.mapTo(HashSet()) { it.id }
        val wanted = when (playing.status) {
            PlayerStatus.Empty -> false
            PlayerStatus.Ready, PlayerStatus.Failed -> playing.queue.any { it.id in played }
            PlayerStatus.Playing, PlayerStatus.Paused -> true
        }
        if (!wanted) {
            leave()
            last = playing
            return
        }
        val open = session ?: enter() ?: return
        val first = last == null
        val jumped = !first && last?.playhead?.jump != playing.playhead.jump
        try {
            open.publish(stateOf(playing))
            if (jumped) open.seeked(playing.playhead.at(clock()) * MICROS_PER_MS)
        } catch (e: Exception) {
            log.warn("The desktop's media session did not take what plays", e)
        }
        last = playing
    }

    private fun enter(): MediaSession? {
        if (refused) return null
        val opened = try {
            open()
        } catch (e: Exception) {
            log.warn("No media session on this desktop", e)
            null
        } catch (e: LinkageError) {
            log.warn("No media session on this desktop", e)
            null
        }
        if (opened == null) {
            refused = true
            return null
        }
        // Before anything is said: the desktop asks whether there are buttons once, and early.
        val _ = opened.onCommand { command -> commandOf(command)?.let(run) }
        session = opened
        last = null
        return opened
    }

    private fun leave() {
        session?.close()
        session = null
    }

    private fun stateOf(playing: NowPlaying): SessionState {
        val track = playing.track
        val picture = track?.picture
        if (picture !== cover?.first) cover = picture?.let { it to coverUrl(it) }
        return SessionState(
            playback = when (playing.status) {
                PlayerStatus.Playing -> PlaybackState.PLAYING
                PlayerStatus.Paused, PlayerStatus.Ready -> PlaybackState.PAUSED
                PlayerStatus.Empty, PlayerStatus.Failed -> PlaybackState.STOPPED
            },
            metadata = TrackMetadata(
                title = track?.title,
                artists = listOfNotNull(track?.artist),
                album = track?.album,
                durationMicros = playing.durationMs?.times(MICROS_PER_MS),
                artUrl = cover?.second,
                trackId = track?.id,
            ),
            positionMicros = playing.playhead.at(clock()).let { at -> playing.durationMs?.let(at::coerceAtMost) ?: at } * MICROS_PER_MS,
            canPlay = true,
            canPause = PlayerAbility.Pause in playing.can,
            canGoNext = PlayerAbility.Next in playing.can,
            canGoPrevious = PlayerAbility.Previous in playing.can,
            canSeek = PlayerAbility.Seek in playing.can,
            rate = playing.playhead.rate.toDouble(),
            volume = playing.volume.toDouble(),
            // Absent, not off, where nothing can repeat: a button is drawn for off.
            loop = if (PlayerAbility.Repeat !in playing.can) null else when (playing.repeat) {
                RepeatMode.Off -> LoopMode.NONE
                RepeatMode.One -> LoopMode.TRACK
                RepeatMode.Queue -> LoopMode.PLAYLIST
            },
        )
    }

    private companion object {
        val log = LoggerFactory.getLogger(Published::class.java)
        val POSITION_SAID = 1.seconds
        val VOLUME_SETTLES = 100.milliseconds
        const val MICROS_PER_MS = 1_000L

        fun commandOf(command: SessionCommand): PlayerCommand? = when (command) {
            SessionCommand.Play -> PlayerCommand.Play
            SessionCommand.Pause -> PlayerCommand.Pause
            SessionCommand.PlayPause -> PlayerCommand.Toggle
            SessionCommand.Stop -> PlayerCommand.Stop
            SessionCommand.Next -> PlayerCommand.Next
            SessionCommand.Previous -> PlayerCommand.Previous
            is SessionCommand.Seek -> PlayerCommand.SeekBy(command.offsetMicros / MICROS_PER_MS)
            is SessionCommand.SetPosition -> PlayerCommand.SeekTo(command.positionMicros / MICROS_PER_MS, command.trackId)
            is SessionCommand.SetVolume -> PlayerCommand.SetVolume(command.volume.toFloat())
            is SessionCommand.SetLoop -> PlayerCommand.SetRepeat(
                when (command.loop) {
                    LoopMode.NONE -> RepeatMode.Off
                    LoopMode.TRACK -> RepeatMode.One
                    LoopMode.PLAYLIST -> RepeatMode.Queue
                },
            )
            // Never offered by the state above, and named so one added upstream stops the build.
            is SessionCommand.SetShuffle, is SessionCommand.SetFullscreen, SessionCommand.Raise, SessionCommand.Quit -> null
        }
    }
}

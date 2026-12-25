package dev.hivens.backgrounds.skinema

import dev.hivens.playback.api.Picture
import dev.hivens.playback.api.Playback
import dev.hivens.playback.api.PlaybackPhase
import dev.hivens.playback.api.PlaybackState
import dev.hivens.player.api.ChannelClaim
import dev.hivens.player.api.ChannelPlayer
import dev.hivens.player.api.NowPlaying
import dev.hivens.player.api.PlayerAbility
import dev.hivens.player.api.PlayerCommand
import dev.hivens.player.api.PlayerStatus
import dev.hivens.player.api.RepeatMode
import dev.hivens.player.api.fileTrack
import dev.hivens.player.api.tagged
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.nio.file.Path

/** The linked wallpaper on the channel: one clip, with nothing before it and nothing after. */
internal class WallpaperPlayer(private val linked: StateFlow<WallpaperClip?>, scope: CoroutineScope) : ChannelPlayer {
    override val claim = ChannelClaim()
    private val shown = MutableStateFlow(NowPlaying())
    override val now: StateFlow<NowPlaying> = shown.asStateFlow()

    /** The lap goes round or it does not, as the wallpaper's settings say until a player says otherwise. */
    private val repeat = MutableStateFlow(RepeatMode.One)

    @Volatile
    private var playback: Playback? = null

    @Volatile
    private var held = false

    init {
        val _ = scope.launch {
            var before: WallpaperClip? = null
            linked.collectLatest { clip ->
                // The same wallpaper made anew for a setting stays where it was among the players, and as quiet as it was.
                val anew = clip != null && clip.file == before?.file
                before = clip
                if (clip == null) {
                    claim.drop()
                    shown.value = NowPlaying()
                } else {
                    if (anew) clip.hush(!held) else claim.take()
                    follow(clip)
                }
            }
        }
    }

    private suspend fun follow(clip: WallpaperClip) {
        val opened = clip.playback()
        playback = opened
        try {
            combine(opened.state, clip.volume, repeat, clip.picture) { state, volume, mode, picture -> playing(clip, state, volume, mode, picture) }.collect { shown.value = it }
        } finally {
            playback = null
            opened.close()
        }
    }

    private fun playing(clip: WallpaperClip, state: PlaybackState, volume: Float, repeat: RepeatMode, picture: Picture?): NowPlaying {
        val track = fileTrack(idOf(clip.file), clip.file).tagged(state.tags, state.cover ?: picture)
        return NowPlaying(
            status = when (state.phase) {
                PlaybackPhase.Opening, PlaybackPhase.Playing -> PlayerStatus.Playing
                PlaybackPhase.Paused -> PlayerStatus.Paused
                PlaybackPhase.Ended -> PlayerStatus.Ready
                PlaybackPhase.Failed -> PlayerStatus.Failed
            },
            track = track,
            playhead = state.playhead,
            durationMs = state.durationMs,
            volume = volume,
            queue = listOf(track),
            index = 0,
            repeat = repeat,
            can = buildSet {
                add(PlayerAbility.Pause)
                add(PlayerAbility.Repeat)
                if (state.durationMs != null) add(PlayerAbility.Seek)
            },
        )
    }

    override fun run(command: PlayerCommand) {
        val clip = linked.value ?: return
        val open = playback ?: return
        when (command) {
            PlayerCommand.Play -> open.play()
            PlayerCommand.Pause -> open.pause()
            PlayerCommand.Toggle -> if (shown.value.status == PlayerStatus.Playing) open.pause() else open.play()
            PlayerCommand.Stop -> {
                open.pause()
                open.seek(0L)
            }
            is PlayerCommand.SeekTo -> if (command.track == null || command.track == shown.value.track?.id) open.seek(command.positionMs)
            is PlayerCommand.SeekBy -> open.seek(shown.value.playhead.at(System.nanoTime()) + command.offsetMs)
            is PlayerCommand.SetVolume -> {
                clip.setLevel(command.volume)
                clip.persist(clip.volume.value)
            }
            is PlayerCommand.SetRepeat -> {
                repeat.value = command.mode
                open.setLoop(command.mode != RepeatMode.Off)
            }
            // What the wall plays is chosen in its settings.
            PlayerCommand.Next, PlayerCommand.Previous, is PlayerCommand.PlayAt, is PlayerCommand.RemoveAt, is PlayerCommand.Open, is PlayerCommand.Enqueue -> Unit
        }
    }

    override fun hold(held: Boolean) {
        // Ahead of the clip: one that comes in its place meanwhile reads it.
        this.held = held
        linked.value?.hush(!held)
    }

    private companion object {
        /** Without the path, which every program on the desktop would read in the media session. */
        fun idOf(file: Path): String = "wallpaper:${Integer.toHexString(file.hashCode())}"
    }
}

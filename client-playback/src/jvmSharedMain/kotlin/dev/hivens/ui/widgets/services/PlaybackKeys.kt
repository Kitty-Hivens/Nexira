package dev.hivens.ui.widgets.services

import dev.hivens.ui.audio.PlaybackState
import dev.hivens.ui.audio.RepeatMode
import dev.hivens.ui.audio.TrackInfo
import dev.hivens.widget.model.ScopeLevel
import dev.hivens.widget.model.SourceKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.nio.file.Path

/** What a widget that plays sound reads, whoever answers it. */
object PlaybackKeys {
    /**
     * The player every widget that plays sound reads and drives, one for the app, so two players drawn at once are two
     * views of one queue. Answered by whatever plays sound where the interface runs, and missing where nothing does.
     */
    val Player: SourceKey<MusicPlayerService> = SourceKey("playback.player", ScopeLevel.App)
}

/**
 * A player with nothing loaded that does nothing asked of it: what a gallery and an editor draw a player widget on,
 * where nothing should sound.
 */
object IdlePlayer : MusicPlayerService {
    override val state: StateFlow<PlaybackState> = MutableStateFlow(PlaybackState.Idle)
    override val volume: StateFlow<Float> = MutableStateFlow(1f)
    override val track: StateFlow<TrackInfo?> = MutableStateFlow(null)
    override val queue: StateFlow<List<Path>> = MutableStateFlow(emptyList())
    override val queueIndex: StateFlow<Int> = MutableStateFlow(-1)
    override val repeat: StateFlow<RepeatMode> = MutableStateFlow(RepeatMode.Off)

    override fun seek(positionMs: Long) = Unit
    override fun setVolume(level: Float) = Unit
    override fun play() = Unit
    override fun pause() = Unit
    override fun stop() = Unit
    override fun setRepeat(mode: RepeatMode) = Unit
    override fun open(files: List<Path>) = Unit
    override fun enqueue(files: List<Path>) = Unit
    override fun playAt(index: Int) = Unit
    override fun skipToNext() = Unit
    override fun skipToPrevious() = Unit
    override fun removeAt(index: Int) = Unit
}

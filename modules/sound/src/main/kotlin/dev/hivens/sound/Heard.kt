package dev.hivens.sound

import dev.hivens.sound.api.SoundSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.launch

/** How loud the sounds are under music, of what they are otherwise. */
internal const val UNDER_MUSIC = 0.5f

/**
 * Keeps [mixer] as loud as [settings] say, quieter while [music] plays and silent while a game runs ([playing]), and answers
 * whether a sound started now is heard. Right from the first read.
 */
internal fun heard(
    mixer: SoundMixer,
    settings: StateFlow<SoundSettings>,
    playing: StateFlow<Boolean>,
    music: StateFlow<Boolean>?,
    scope: CoroutineScope,
): StateFlow<Boolean> {
    val under = music ?: MutableStateFlow(false)
    fun apply(set: SoundSettings, game: Boolean, quiet: Boolean): Boolean {
        val volume = if (set.enabled && !game) set.volume.coerceIn(0f, 1f) else 0f
        mixer.volume = volume
        if (quiet) mixer.quieten(MUSIC, UNDER_MUSIC) else mixer.release(MUSIC)
        return volume > 0f
    }
    val heard = MutableStateFlow(apply(settings.value, playing.value, under.value))
    val _ = scope.launch(start = CoroutineStart.UNDISPATCHED) {
        combine(settings, playing, under, ::apply).collect { heard.value = it }
    }
    return heard
}

private const val MUSIC = "music"

/** One thing of this state, as a state of its own for as long as [scope] lives. */
internal fun <T, R> StateFlow<T>.mapped(scope: CoroutineScope, read: (T) -> R): StateFlow<R> = map(read).stateIn(scope, SharingStarted.Eagerly, read(value))

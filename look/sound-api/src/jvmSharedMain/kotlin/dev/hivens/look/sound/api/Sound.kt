package dev.hivens.look.sound.api

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import dev.hivens.look.manager.api.LookAxis
import dev.hivens.sound.api.SoundOut
import dev.hivens.sound.api.rememberSoundOut
import kotlin.random.Random

/**
 * The sound axis: the sound a widget makes, asked by what just happened under the person's hand, answered as one
 * [SoundAnswers] by the provider the person's choice names, and by [SoundAnswers.BASE], silence, when no provider is
 * chosen for the axis. A widget plays it with [rememberSounds].
 *
 * A pack and the person's choice name it by [SoundApi.AXIS], and a provider answers it by naming that id as its axis
 * and [SoundApi.VERSION] as its contract.
 */
object Sound : LookAxis<SoundAnswers>(SoundApi.AXIS, SoundApi.VERSION, SoundAnswers::class, SoundAnswers.BASE) {
    override val label: String = "sound.name"

    /** See [SoundAnswers.cue]. */
    @Composable
    @ReadOnlyComposable
    fun cue(role: SoundRole): SoundCue? = local.current.cue(role)
}

/**
 * The look's sounds as a widget plays them. Everything is worked out as it is played, and nothing where nothing is heard, so an
 * interface with its sounds off makes no clip.
 */
@Stable
class Sounds internal constructor(private val answers: SoundAnswers, private val out: () -> SoundOut) {
    /**
     * Plays the sound of [role], if the look has one. [pan] places it from -1, the left, to 1, the right. [pitch] above 1 is
     * higher, for a sound that follows a value.
     */
    fun play(role: SoundRole, pan: Float = 0f, pitch: Float = 1f) {
        val out = out()
        if (out === SoundOut.Silent) return
        val cue = answers.cue(role) ?: return
        val spread = if (cue.pitchSpread > 0f) (Random.nextFloat() * 2f - 1f) * cue.pitchSpread else 0f
        out.play(cue.clip, cue.gain, pan, pitch * (1f + spread))
    }
}

/** The look's sounds here, to [Sounds.play] as things happen: from a press handler, or each time a value moves a step. */
@Composable
fun rememberSounds(): Sounds {
    val answers = Sound.local.current
    val out = rememberSoundOut()
    return remember(answers, out) { Sounds(answers, out) }
}

/** What plays the look's sound of one [role], placed by the pan it is given. */
@Composable
fun rememberSound(role: SoundRole): (pan: Float) -> Unit {
    val sounds = rememberSounds()
    return remember(sounds, role) { { pan -> sounds.play(role, pan) } }
}

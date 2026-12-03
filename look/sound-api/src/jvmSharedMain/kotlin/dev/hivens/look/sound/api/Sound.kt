package dev.hivens.look.sound.api

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import dev.hivens.look.manager.api.LookAxis
import dev.hivens.sound.api.LocalSoundOut
import kotlin.random.Random

/**
 * The sound axis: the sound a widget makes, asked by what just happened under the person's hand, answered as one
 * [SoundAnswers] by the provider the person's choice names, and by [SoundAnswers.BASE], silence, when no provider is
 * chosen for the axis. A widget plays it with [rememberSound].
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
 * What plays the look's sound of [role] through the composition's sound output, called as it happens: from a press
 * handler, or each time a letter is typed. It does nothing where the look makes no sound for the role.
 *
 * [pan] places it from -1, the left, to 1, the right, for a sound that comes from where it happened.
 */
@Composable
fun rememberSound(role: SoundRole): (pan: Float) -> Unit {
    val cue = Sound.cue(role)
    val out = LocalSoundOut.current
    return remember<(Float) -> Unit>(cue, out) {
        if (cue == null) {
            { _ -> }
        } else {
            { pan ->
                val spread = cue.pitchSpread
                val pitch = if (spread > 0f) 1f + (Random.nextFloat() * 2f - 1f) * spread else 1f
                out.play(cue.clip, cue.gain, pan, pitch)
            }
        }
    }
}

package dev.hivens.look.sound.nx

import dev.hivens.look.sound.api.SoundAnswers
import dev.hivens.look.sound.api.SoundCue
import dev.hivens.look.sound.api.SoundRole

/**
 * The sounds of nx: a dry knock for a press, a breath for what opens, closes or turns, a duller knock for
 * a refusal and one soft tone for a notice. No melody and no interval, which make an interface sound like a game.
 *
 * A pointer passing over things, a letter typed and a step of a slider are silent: they happen too often to be heard.
 */
object NxSounds {
    val answers: SoundAnswers by lazy {
        val cues = SoundRole.entries.associateWith(::make)
        SoundAnswers.build { cue = cues::get }
    }

    private fun make(role: SoundRole): SoundCue? = when (role) {
        SoundRole.Hover, SoundRole.Letter, SoundRole.Step -> null
        SoundRole.Press -> SoundCue(Mallet.clip(0.05f, Mallet.DRY, listOf(Strike(0f, 210f)), attack = 0.0015f, breath = 1.4f), gain = 0.26f, pitchSpread = 0.02f)
        SoundRole.Open -> SoundCue(Mallet.air(0.18f), gain = 0.13f)
        SoundRole.Close -> SoundCue(Mallet.air(0.13f), gain = 0.09f)
        SoundRole.Turn -> SoundCue(Mallet.air(0.08f), gain = 0.10f, pitchSpread = 0.04f)
        SoundRole.Refused -> SoundCue(Mallet.clip(0.09f, Mallet.DRY, listOf(Strike(0f, 120f)), attack = 0.003f, breath = 0.8f), gain = 0.34f)
        SoundRole.Notice -> SoundCue(Mallet.clip(0.5f, Mallet.TONE, listOf(Strike(0f, 587.33f)), attack = 0.008f), gain = 0.20f)
    }
}

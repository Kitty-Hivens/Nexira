package dev.hivens.look.sound.pixel

import dev.hivens.look.manager.api.LookAnswers
import dev.hivens.look.manager.api.LookApi
import dev.hivens.look.manager.api.LookContext
import dev.hivens.look.manager.api.LookProvider
import dev.hivens.look.sound.api.Sound
import dev.hivens.look.sound.api.SoundAnswers
import dev.hivens.look.sound.api.SoundApi
import dev.hivens.look.sound.api.SoundCue
import dev.hivens.look.sound.api.SoundRole
import dev.hivens.look.sound.pixel.Chip.Low
import dev.hivens.look.sound.pixel.Chip.Noise
import dev.hivens.look.sound.pixel.Chip.clip
import dev.hivens.look.sound.pixel.Chip.pluck
import dev.hivens.look.sound.pixel.Chip.square
import dev.hivens.look.sound.pixel.Chip.swell
import dev.hivens.look.sound.pixel.Chip.sweep
import dev.hivens.look.sound.pixel.Chip.triangle
import dev.hivens.sound.api.SoundApi as ClipsApi
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings
import dev.hivens.module.ApiVersion

/**
 * The pixel sound provider as the application carries it: brought in by the look manager where the person's choice
 * names pixel for sound. It answers the sound axis ([PixelSoundProvider]) and keeps nothing of the person's.
 */
object SoundPixelModule : CompiledModule {
    /** What a requirement names this module by. */
    const val ID: String = "nexira.look.sound.pixel"

    /** The family it answers the sound axis as, which a pack names it by. */
    const val FAMILY: String = "pixel"

    override val id: String = ID
    override val name: String = "sound.pixel.name"
    override val strings: ModuleStrings = ModuleStrings.resources(SoundPixelModule::class.java, ID)
    override val requires: Map<String, ApiVersion> = mapOf(LookApi.ID to LookApi.VERSION, SoundApi.ID to SoundApi.VERSION)

    // The clips it makes are the sound API's. Without what plays them nothing is heard.
    override val uses: Map<String, ApiVersion> = mapOf(ClipsApi.ID to ClipsApi.VERSION)
    override val contributions: List<ModuleContribution> = listOf(PixelSoundProvider)
}

/** The pixel family of the sound axis: [PixelSounds.answers]. */
internal object PixelSoundProvider : LookProvider<SoundAnswers> {
    override val axis: String = Sound.id
    override val family: String = SoundPixelModule.FAMILY
    override val contract = SoundApi.VERSION
    override val label: String = "sound.pixel.provider"

    override fun open(context: LookContext): LookAnswers<SoundAnswers> = LookAnswers.of(PixelSounds.answers)
}

/**
 * The sounds of an old game console for every role: a short tick for a hover, a falling blip for a press, two notes
 * up for an opening and down for a closing, a breath of noise for a page, a tiny voice blip for a letter or a step, a low buzz
 * for a refusal and three notes for a notice. Made the first time they are asked for, in a few milliseconds.
 */
object PixelSounds {
    /** Every role answered with its sound. */
    val answers: SoundAnswers by lazy {
        val cues = SoundRole.entries.associateWith(::make)
        SoundAnswers.build { cue = cues::get }
    }

    private val blip by lazy {
        clip(0.028f, level = 0.5f, softenHz = 5_000f) { t -> square(440.0 * t) * pluck(t, attack = 0.001f, decay = 0.012f) }
    }

    private fun make(role: SoundRole): SoundCue = when (role) {
        SoundRole.Hover -> SoundCue(
            clip(0.016f, level = 0.5f) { t -> square(1_568.0 * t, duty = 0.125f) * pluck(t, attack = 0.001f, decay = 0.005f) },
            gain = 0.22f,
            pitchSpread = 0.03f,
        )
        SoundRole.Press -> {
            val click = Noise(11)
            SoundCue(
                clip(0.07f, level = 0.6f) { t ->
                    val tone = square(sweep(t, 660f, 330f, 0.05f)) * pluck(t, decay = 0.022f)
                    tone + if (t < 0.003f) click.next() * 0.6f * (1f - t / 0.003f) else 0f
                },
                gain = 0.5f,
                pitchSpread = 0.02f,
            )
        }
        SoundRole.Open -> SoundCue(notes(listOf(523.25f, 783.99f), step = 0.05f, decay = 0.04f, duty = 0.25f), gain = 0.42f)
        SoundRole.Close -> SoundCue(notes(listOf(783.99f, 523.25f), step = 0.05f, decay = 0.035f, duty = 0.25f), gain = 0.38f)
        SoundRole.Turn -> {
            val air = Noise(23)
            val low = Low()
            val body = Low()
            SoundCue(
                clip(0.14f, level = 0.6f, softenHz = 9_000f) { t ->
                    val shape = swell(t, 0.14f, peak = 0.35f)
                    // The corner opens as the page lifts and closes as it lands, under a little rumble taken away.
                    val bright = low.step(air.next(), 1_200f + 5_000f * shape)
                    bright - body.step(bright, 300f) * 0.8f
                },
                gain = 0.45f,
                pitchSpread = 0.08f,
            )
        }
        // A letter and a step are the same small voice: a run of them chatters, each a little higher or lower.
        SoundRole.Letter, SoundRole.Step -> SoundCue(blip, gain = 0.2f, pitchSpread = 0.08f)
        SoundRole.Refused -> SoundCue(
            clip(0.15f, level = 0.6f, softenHz = 3_000f) { t ->
                val on = t < 0.055f || t in 0.085f..0.14f
                if (on) square(110.0 * t, duty = 0.4f) * 0.9f else 0f
            },
            gain = 0.38f,
        )
        SoundRole.Notice -> SoundCue(notes(listOf(1_046.5f, 1_318.5f, 1_568f), step = 0.06f, decay = 0.05f, wave = Wave.Triangle), gain = 0.4f)
    }

    private enum class Wave { Square, Triangle }

    /** [pitches] one after another [step] seconds apart, each ringing on under the next with the time constant [decay]. */
    private fun notes(pitches: List<Float>, step: Float, decay: Float, duty: Float = 0.5f, wave: Wave = Wave.Square) =
        clip(step * (pitches.size - 1) + decay * 5f, level = 0.6f) { t ->
            pitches.withIndex().sumOf { (i, hz) ->
                val at = t - i * step
                if (at < 0f) 0.0
                else {
                    val cycles = hz.toDouble() * at
                    val tone = if (wave == Wave.Square) square(cycles, duty) else triangle(cycles)
                    (tone * pluck(at, decay = decay)).toDouble()
                }
            }.toFloat()
        }
}

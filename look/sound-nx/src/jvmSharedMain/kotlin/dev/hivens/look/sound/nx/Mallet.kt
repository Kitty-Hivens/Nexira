package dev.hivens.look.sound.nx

import dev.hivens.sound.api.SoundClip
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/** One tone of a struck bar: [ratio] over the note, [level] beside the others, gone after about [ring] seconds. */
internal class Partial(val ratio: Float, val level: Float, val ring: Float)

/** One strike [at] seconds in, of [hz], as loud as [level]. */
internal class Strike(val at: Float, val hz: Float, val level: Float = 1f)

/** Struck wood and bars, as sums of sines that die away. No square wave and no hiss, so a sound heard all day stays soft. */
internal object Mallet {
    const val RATE = 48_000

    /** A dry knock: gone before it is heard as a note. */
    val DRY = listOf(Partial(1f, 1f, 0.008f), Partial(2.3f, 0.35f, 0.004f))

    /** One soft tone, for what may be missed otherwise. */
    val TONE = listOf(Partial(1f, 1f, 0.11f), Partial(2f, 0.10f, 0.05f))

    /** [strikes] of [tones], [seconds] long, each met softly over [attack] seconds. [breath] adds the felt of the mallet, a little dull noise. */
    fun clip(seconds: Float, tones: List<Partial>, strikes: List<Strike>, attack: Float = 0.003f, breath: Float = 0f): SoundClip {
        val samples = FloatArray((seconds * RATE).toInt())
        for (strike in strikes) {
            val felt = Random(7)
            var dull = 0f
            for (i in (strike.at * RATE).toInt() until samples.size) {
                val t = i.toFloat() / RATE - strike.at
                val rise = if (t < attack) sin(t / attack * PI.toFloat() / 2f) else 1f
                var sum = 0f
                for (tone in tones) sum += tone.level * exp(-t / tone.ring) * sin(2.0 * PI * strike.hz * tone.ratio * t).toFloat()
                if (breath > 0f) {
                    dull += (felt.nextFloat() * 2f - 1f - dull) * 0.12f
                    sum += breath * dull * exp(-t / 0.006f)
                }
                samples[i] += sum * rise * strike.level
            }
        }
        return finished(samples)
    }

    /** Noise under a hump, its corner opening and closing with it: paper moved past. */
    fun air(seconds: Float): SoundClip {
        val noise = Random(23)
        var low = 0f
        var rumble = 0f
        return finished(FloatArray((seconds * RATE).toInt()) { i ->
            val x = i / (seconds * RATE)
            val hump = sin(PI.toFloat() * x).let { it * it }
            low += (noise.nextFloat() * 2f - 1f - low) * (0.05f + 0.13f * hump)
            rumble += (low - rumble) * 0.03f
            (low - rumble) * hump
        })
    }

    /** Brought to one level and let end on nothing. */
    private fun finished(samples: FloatArray): SoundClip {
        val tail = minOf(samples.size, RATE / 100)
        for (k in 0 until tail) samples[samples.size - 1 - k] *= k.toFloat() / tail
        val peak = samples.maxOf(::abs)
        if (peak > 0f) for (i in samples.indices) samples[i] *= LEVEL / peak
        return SoundClip.mono(RATE, samples)
    }

    private const val LEVEL = 0.7f
}

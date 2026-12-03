package dev.hivens.look.sound.pixel

import dev.hivens.sound.api.SoundClip
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random

/**
 * A small sound chip: square and triangle waves and noise, shaped by envelopes, at [RATE]. What it plays is written as
 * a function of time and mixed into a clip, the way an old console's sound driver steps its channels.
 */
internal object Chip {
    const val RATE = 48_000

    /** A clip [seconds] long of what [voice] plays at each moment, softened by a gentle low pass and brought to [level] at its loudest. */
    fun clip(seconds: Float, level: Float, softenHz: Float = 7_000f, voice: (t: Float) -> Float): SoundClip {
        val samples = FloatArray((seconds * RATE).toInt())
        val soften = onePole(softenHz)
        var low = 0f
        for (i in samples.indices) {
            low += (voice(i.toFloat() / RATE) - low) * soften
            samples[i] = low
        }
        // A last few milliseconds faded out, so no clip ends on a step.
        val tail = minOf(samples.size, RATE / 250)
        for (k in 0 until tail) samples[samples.size - 1 - k] *= k.toFloat() / tail
        val peak = samples.maxOf(::abs)
        if (peak > 0f) for (i in samples.indices) samples[i] *= level / peak
        return SoundClip.mono(RATE, samples)
    }

    /** A square wave of [duty] at the phase [cycles] has run, between -1 and 1. */
    fun square(cycles: Double, duty: Float = 0.5f): Float = if (cycles - floor(cycles) < duty) 1f else -1f

    /** A triangle wave at the phase [cycles] has run, between -1 and 1. */
    fun triangle(cycles: Double): Float {
        val p = (cycles - floor(cycles)).toFloat()
        return if (p < 0.5f) 4f * p - 1f else 3f - 4f * p
    }

    /** Cycles a tone run [t] seconds after starting at [from] hertz and gliding exponentially to [to] over [glide] seconds. */
    fun sweep(t: Float, from: Float, to: Float, glide: Float): Double {
        if (from == to) return from.toDouble() * t
        val k = ln(to / from) / glide
        val within = minOf(t, glide)
        val cycles = from / k * (exp(k * within) - 1f)
        return cycles.toDouble() + if (t > glide) to.toDouble() * (t - glide) else 0.0
    }

    /** A note's loudness [t] seconds in: up in [attack] seconds, then dying away with the time constant [decay]. */
    fun pluck(t: Float, attack: Float = 0.002f, decay: Float): Float =
        if (t < 0f) 0f else if (t < attack) t / attack else exp(-(t - attack) / decay)

    /** A hump that rises from nothing at 0 to its top at [peak] of [length] and falls back to nothing at [length]. */
    fun swell(t: Float, length: Float, peak: Float = 0.4f): Float {
        if (t <= 0f || t >= length) return 0f
        val x = t / length
        return if (x < peak) sin(x / peak * PI.toFloat() / 2f) else sin((1f - x) / (1f - peak) * PI.toFloat() / 2f)
    }

    /** White noise from a seeded source, the same every time a clip is made. */
    class Noise(seed: Int) {
        private val random = Random(seed)
        fun next(): Float = random.nextFloat() * 2f - 1f
    }

    /** The share a one-pole low pass at [hz] moves each sample. */
    fun onePole(hz: Float): Float = (1.0 - exp(-2.0 * PI * hz / RATE)).toFloat().coerceIn(0f, 1f)

    /** A low pass whose corner moves while it runs. */
    class Low {
        private var y = 0f
        fun step(x: Float, hz: Float): Float {
            y += (x - y) * onePole(max(hz, 20f))
            return y
        }
    }
}

package dev.hivens.village

import dev.hivens.sound.api.SoundClip
import dev.hivens.sound.api.SoundLoop
import dev.hivens.sound.api.SoundOut
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * What the village sounds like, played through [out] as the world steps: the wind over the snow, louder as it gusts
 * and at night, the soft fall and fine crackle of snow coming off a ledge or swept up by the pointer, a snowball's throw
 * and its burst, the thump of someone knocked over into the snow, the campfire
 * murmuring and crackling, louder as the pointer comes near it, with a whoosh when a log goes on, and on New Year's
 * night the boom of each burst, late as a far one is, with a crackle after the glittering ones.
 *
 * The sounds are made in code the first time they are needed, so there is no recording to ship.
 */
internal class SceneSounds(private val out: SoundOut, private val clips: Lazy<SceneClips> = lazy { SceneClips() }) : AutoCloseable {
    private val random = Random(41)
    private var wind: SoundLoop? = null
    private var fire: SoundLoop? = null
    private var now = 0f
    private var nextSweep = 0f
    private var nextTip = 0f
    private var sweptOwed = 0f
    private var sweptAt = 0f
    private val later = ArrayList<Later>()

    private class Later(val at: Float, val clip: SoundClip, val gain: Float, val pan: Float, val pitch: Float)

    /** Makes the sounds, which takes a moment: called off the drawing thread before the first [hear]. */
    fun prepare() {
        val _ = clips.value
    }

    /**
     * Hears what [world] did in the last [dt] seconds, on art [width] columns wide, and takes it off the world's hands.
     * Until the sounds are made it hears nothing.
     */
    fun hear(world: World, width: Int, dark: Boolean, dt: Float) {
        if (!clips.isInitialized()) {
            world.forgetHeard()
            return
        }
        now += dt
        val sounds = clips.value
        val snow = world.snow
        if (snow != null) {
            // A gentle wind by day, a fuller one at night, each rising with the gusts.
            val strength = ((snow.wind + 2f) / 14f).coerceIn(0f, 1f)
            val gain = (0.025f + 0.07f * strength) * if (dark) 1.25f else 0.8f
            val loop = wind ?: out.loop(sounds.wind, gain = 0f).also { wind = it }
            loop.gain = gain
            loop.pan = (snow.wind / 20f).coerceIn(-0.3f, 0.3f)
            for (h in snow.heard) {
                val pan = panAt(h.x, width)
                when (h.kind) {
                    SnowSim.Kind.Shed -> out.play(
                        sounds.crunch[random.nextInt(sounds.crunch.size)],
                        gain = (0.18f + sqrt(h.amount) * 0.22f).coerceAtMost(0.6f), pan = pan, pitch = 0.88f + random.nextFloat() * 0.24f,
                    )
                    SnowSim.Kind.Swept -> {
                        sweptOwed += h.amount
                        sweptAt = h.x
                    }
                    SnowSim.Kind.Tipped -> if (now >= nextTip) {
                        nextTip = now + 0.15f
                        out.play(sounds.tip, gain = 0.14f, pan = pan, pitch = 0.9f + random.nextFloat() * 0.3f)
                    }
                    // A throw is a quick swish of the arm, higher than a sweep, louder the harder it went.
                    SnowSim.Kind.Thrown -> out.play(
                        sounds.swish[random.nextInt(sounds.swish.size)],
                        gain = 0.1f + 0.22f * h.amount, pan = pan, pitch = 1.25f + random.nextFloat() * 0.15f,
                    )
                    SnowSim.Kind.Splat -> out.play(sounds.crunch[random.nextInt(sounds.crunch.size)], gain = 0.3f, pan = pan, pitch = 1.2f + random.nextFloat() * 0.15f)
                    // The ball bursting on them, and a moment later the heavier thump of them landing in the snow.
                    SnowSim.Kind.Knocked -> {
                        out.play(sounds.crunch[random.nextInt(sounds.crunch.size)], gain = 0.4f, pan = pan, pitch = 1.1f + random.nextFloat() * 0.1f)
                        later += Later(now + 0.22f, sounds.crunch[random.nextInt(sounds.crunch.size)], 0.36f, pan, 0.7f + random.nextFloat() * 0.08f)
                    }
                }
            }
            snow.heard.clear()
            // A sweep is heard at most a dozen times a second, as loud as the snow it took since.
            if (sweptOwed > 0f && now >= nextSweep) {
                nextSweep = now + 0.08f
                out.play(
                    sounds.swish[random.nextInt(sounds.swish.size)],
                    gain = (0.1f + sweptOwed * 0.35f).coerceAtMost(0.45f), pan = panAt(sweptAt, width), pitch = 0.9f + random.nextFloat() * 0.25f,
                )
                sweptOwed = 0f
            }
        } else {
            wind?.close()
            wind = null
        }
        world.fire?.let { f ->
            val pan = panAt(f.x.toFloat(), width)
            // Heard faintly across the village, and close up when the pointer is at it.
            val loop = fire ?: out.loop(sounds.fire, gain = 0f, pan = pan).also { fire = it }
            loop.gain = (0.08f + 0.45f * f.near) * f.heat.coerceAtMost(1f)
            loop.pan = pan
            repeat(f.fed) {
                out.play(sounds.whoosh, gain = 0.42f, pan = pan, pitch = 0.9f + random.nextFloat() * 0.2f)
                later += Later(now + 0.12f, sounds.crackle, 0.12f, pan, 1.1f + random.nextFloat() * 0.2f)
            }
            f.listened()
        }
        world.fireworks?.let { f ->
            for (b in f.booms) {
                val pan = panAt(b.x, width)
                // Far off, so heard a little after it is seen.
                val delay = 0.25f + random.nextFloat() * 0.5f
                later += Later(now + delay, sounds.boom, 0.32f + random.nextFloat() * 0.1f, pan, 0.85f + random.nextFloat() * 0.3f)
                if (b.crackles) later += Later(now + delay + 0.35f, sounds.crackle, 0.16f, pan, 0.9f + random.nextFloat() * 0.2f)
            }
            f.booms.clear()
        }
        if (later.isNotEmpty()) {
            val due = later.filter { it.at <= now }
            due.forEach { out.play(it.clip, it.gain, it.pan, it.pitch) }
            later.removeAll(due)
        }
    }

    private fun panAt(x: Float, width: Int): Float = ((x / width) * 2f - 1f).coerceIn(-1f, 1f) * 0.7f

    override fun close() {
        wind?.close()
        wind = null
        fire?.close()
        fire = null
        later.clear()
    }
}

/** Takes what the world did off its hands where nobody listens, so it does not pile up. */
internal fun World.forgetHeard() {
    snow?.heard?.clear()
    fireworks?.booms?.clear()
    fire?.listened()
}

/**
 * The village's sounds, made in code: noise shaped by filters and envelopes the way a foley artist shapes a recording.
 * Snow is a soft thump of falling mass under a crackle of many tiny breaks, each a millisecond or two of bright noise.
 */
internal class SceneClips {
    /** Eight seconds of wind that loop without a seam. */
    val wind: SoundClip = windLoop(8f)

    /** Snow falling off a ledge, a few takes to choose from. */
    val crunch: List<SoundClip> = List(4) { snowFall(seed = 100 + it, seconds = 0.34f, mass = 1f, grains = 46) }

    /** Snow swept up, lighter and shorter. */
    val swish: List<SoundClip> = List(3) { snowFall(seed = 200 + it, seconds = 0.2f, mass = 0.35f, grains = 22, brush = 0.6f) }

    /** A small clump tipping off a ledge's end. */
    val tip: SoundClip = snowFall(seed = 300, seconds = 0.12f, mass = 0.5f, grains = 6)

    /** A far burst: a low thud and its rumble. */
    val boom: SoundClip = boom()

    /** Glittering sparks crackling as they fade. */
    val crackle: SoundClip = crackle()

    /** Six seconds of campfire that loop without a seam: the murmur of the flames, a hiss, and the crackle of the wood. */
    val fire: SoundClip = fireLoop(6f)

    /** A log thrown on: the fire catching it with a rush of air. */
    val whoosh: SoundClip = whoosh()

    private fun windLoop(seconds: Float): SoundClip {
        val length = (seconds * RATE).toInt()
        val fade = RATE / 2
        val random = Random(7)
        val low = Resonant()
        val high = Resonant()
        val dull = Low(2)
        val raw = FloatArray(length + fade)
        for (i in raw.indices) {
            val t = i.toFloat() / RATE
            // Moves that repeat with the loop, so its two ends agree.
            val sway = 0.5f + 0.5f * sin(2f * PI.toFloat() * t / seconds) * sin(2f * PI.toFloat() * 3f * t / seconds + 1f)
            val gust = 0.55f + 0.45f * sin(2f * PI.toFloat() * 2f * t / seconds + 0.4f).coerceAtLeast(-0.6f)
            val noise = random.nextFloat() * 2f - 1f
            val body = dull.step(low.band(noise, 130f + 200f * sway, 1.4f), 650f)
            val whistle = high.band(noise, 820f + 520f * sway, 7f) * 0.1f * gust
            raw[i] = (body + whistle) * gust
        }
        // The tail laid over the head with an equal-power fade, so the loop goes round with no step.
        val samples = FloatArray(length) { raw[it] }
        for (k in 0 until fade) {
            val share = k.toFloat() / fade
            val inGain = sin(share * PI.toFloat() / 2f)
            val outGain = sin((1f - share) * PI.toFloat() / 2f)
            samples[k] = raw[k] * inGain + raw[length + k] * outGain
        }
        return normalised(samples, 0.7f)
    }

    /**
     * Snow coming down: a thump of [mass] filtered low, a [brush] of airy noise, and [grains] tiny breaks scattered over
     * the first part of it, most of them early.
     */
    private fun snowFall(seed: Int, seconds: Float, mass: Float, grains: Int, brush: Float = 0.2f): SoundClip {
        val random = Random(seed)
        val samples = FloatArray((seconds * RATE).toInt())
        val thump = Low()
        val floor = Low(2)
        val air = Resonant()
        val soft = Low(2)
        for (i in samples.indices) {
            val t = i.toFloat() / RATE
            val noise = random.nextFloat() * 2f - 1f
            // The mass of it in the low middle, taken off below where a heap of snow has any weight to sound with.
            val mid = thump.step(noise, 1_100f)
            val body = (mid - floor.step(mid, 180f)) * mass * envelope(t, attack = 0.006f, decay = seconds * 0.18f) * 6f
            val hiss = soft.step(air.band(noise, 3_200f, 0.8f), 7_000f) * brush * envelope(t, attack = 0.01f, decay = seconds * 0.3f)
            samples[i] = body + hiss
        }
        repeat(grains) {
            // Breaks crowd the start and thin out, the way a heap settles.
            val at = (random.nextFloat().let { it * it } * seconds * 0.8f * RATE).toInt()
            val length = (RATE * (0.0006f + random.nextFloat() * 0.0022f)).toInt()
            val size = (0.15f + random.nextFloat().let { it * it } * 0.85f) * 0.75f
            val bright = Resonant()
            val tame = Low(2)
            val centre = 2_000f + random.nextFloat() * 4_500f
            for (k in 0 until length) {
                val i = at + k
                if (i >= samples.size) break
                val shape = sin(PI.toFloat() * k / length)
                samples[i] += tame.step(bright.band(random.nextFloat() * 2f - 1f, centre, 1.2f), 8_000f) * size * shape * 3f
            }
        }
        return normalised(samples, 0.8f, fadeOut = true)
    }

    private fun fireLoop(seconds: Float): SoundClip {
        val length = (seconds * RATE).toInt()
        val fade = RATE / 2
        val random = Random(800)
        val roar = Low()
        val air = Resonant()
        val soft = Low(2)
        val raw = FloatArray(length + fade)
        for (i in raw.indices) {
            val t = i.toFloat() / RATE
            // The flames' murmur rises and falls with moves that repeat with the loop.
            val breathe = 0.7f + 0.3f * sin(2f * PI.toFloat() * 3f * t / seconds) * sin(2f * PI.toFloat() * 5f * t / seconds + 0.7f)
            val noise = random.nextFloat() * 2f - 1f
            raw[i] = roar.step(noise, 520f) * 2.6f * breathe + soft.step(air.band(noise, 3_000f, 0.7f), 7_000f) * 0.05f
        }
        // The wood: many small cracks, now and then a sharp snap that rings a moment.
        var t = 0f
        while (t < seconds + 0.5f) {
            t += -ln(1f - random.nextFloat() * 0.999f) / 11f
            val snap = random.nextFloat() < 0.12f
            val at = (t * RATE).toInt()
            val crack = (RATE * (if (snap) 0.004f + random.nextFloat() * 0.004f else 0.0004f + random.nextFloat() * 0.0014f)).toInt().coerceAtLeast(4)
            val size = if (snap) 0.6f + random.nextFloat() * 0.4f else (0.1f + random.nextFloat().let { it * it } * 0.5f)
            val ring = Resonant()
            val centre = if (snap) 900f + random.nextFloat() * 1_400f else 1_800f + random.nextFloat() * 3_500f
            val tame = Low(2)
            for (k in 0 until crack + (if (snap) RATE / 120 else 0)) {
                val i = at + k
                if (i >= raw.size) break
                val drive = if (k < crack) random.nextFloat() * 2f - 1f else 0f
                val shape = if (k < crack) 1f - k.toFloat() / crack else exp(-(k - crack) / (RATE * 0.003f))
                raw[i] += tame.step(ring.band(drive, centre, if (snap) 6f else 1.2f), 8_000f) * size * shape * (if (snap) 4f else 6f)
            }
        }
        val samples = FloatArray(length) { raw[it] }
        for (k in 0 until fade) {
            val share = k.toFloat() / fade
            samples[k] = raw[k] * sin(share * PI.toFloat() / 2f) + raw[length + k] * sin((1f - share) * PI.toFloat() / 2f)
        }
        return normalised(samples, 0.7f)
    }

    private fun whoosh(): SoundClip {
        val random = Random(900)
        val seconds = 0.75f
        val samples = FloatArray((seconds * RATE).toInt())
        val rush = Low()
        for (i in samples.indices) {
            val t = i.toFloat() / RATE
            // The air rushes in, brightening as it rises and darkening as the flame settles.
            val swell = envelope(t, attack = 0.09f, decay = 0.22f)
            samples[i] = rush.step(random.nextFloat() * 2f - 1f, 250f + 1_400f * swell) * swell * 6f
        }
        return normalised(samples, 0.8f, fadeOut = true)
    }

    private fun boom(): SoundClip {
        val random = Random(500)
        val samples = FloatArray((1.6f * RATE).toInt())
        val thud = Low()
        val rumble = Low()
        var phase = 0.0
        for (i in samples.indices) {
            val t = i.toFloat() / RATE
            val hz = 55f + 35f * exp(-t / 0.08f)
            phase += hz / RATE
            val tone = sin(2.0 * PI * phase).toFloat() * envelope(t, attack = 0.004f, decay = 0.3f)
            val noise = random.nextFloat() * 2f - 1f
            val blast = thud.step(noise, 900f) * envelope(t, attack = 0.002f, decay = 0.1f) * 5f
            val tail = rumble.step(noise, 260f) * envelope(t, attack = 0.04f, decay = 0.5f) * 8f
            samples[i] = tone * 0.35f + blast + tail
        }
        return normalised(samples, 0.85f, fadeOut = true)
    }

    private fun crackle(): SoundClip {
        val random = Random(600)
        val seconds = 1.4f
        val samples = FloatArray((seconds * RATE).toInt())
        val pop = Resonant()
        val tame = Low(2)
        var t = 0f
        while (t < seconds) {
            // Many pops at first, fewer as the sparks die.
            t += 0.004f + random.nextFloat() * 0.05f * (1f + t * 2.5f)
            val at = (t * RATE).toInt()
            val length = (RATE * (0.0003f + random.nextFloat() * 0.0012f)).toInt().coerceAtLeast(4)
            val size = (0.3f + random.nextFloat() * 0.7f) * exp(-t / 0.9f)
            for (k in 0 until length) {
                val i = at + k
                if (i >= samples.size) break
                samples[i] += tame.step(pop.band(random.nextFloat() * 2f - 1f, 3_000f, 0.7f), 9_000f) * size * (1f - k.toFloat() / length) * 3f
            }
        }
        return normalised(samples, 0.75f, fadeOut = true)
    }

    /** Up in [attack] seconds, then dying away with the time constant [decay]. */
    private fun envelope(t: Float, attack: Float, decay: Float): Float = if (t < attack) t / attack else exp(-(t - attack) / decay)

    /** [samples] brought to [peak] at their loudest, the last few milliseconds faded out where [fadeOut]. */
    private fun normalised(samples: FloatArray, peak: Float, fadeOut: Boolean = false): SoundClip {
        if (fadeOut) {
            val tail = minOf(samples.size, RATE / 100)
            for (k in 0 until tail) samples[samples.size - 1 - k] *= k.toFloat() / tail
        }
        val loudest = samples.maxOf(::abs)
        if (loudest > 0f) for (i in samples.indices) samples[i] *= peak / loudest
        return SoundClip.mono(RATE, samples)
    }

    /** A low pass of [poles] one-pole stages in a row, each taking a little more off above the corner. */
    private class Low(private val poles: Int = 4) {
        private val y = FloatArray(poles)
        fun step(x: Float, hz: Float): Float {
            val k = 1f - exp(-2f * PI.toFloat() * hz / RATE)
            var v = x
            for (i in 0 until poles) {
                y[i] += (v - y[i]) * k
                v = y[i]
            }
            return v
        }
    }

    /** A state-variable band pass, its centre free to move as it runs. */
    private class Resonant {
        private var low = 0f
        private var band = 0f
        fun band(x: Float, hz: Float, q: Float): Float {
            val f = 2f * sin(PI.toFloat() * hz.coerceAtMost(RATE / 6f) / RATE)
            low += f * band
            val high = x - low - band / q
            band += f * high
            return band
        }
    }

    private companion object {
        const val RATE = 48_000
    }
}

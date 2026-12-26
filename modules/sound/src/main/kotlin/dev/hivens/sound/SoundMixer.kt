package dev.hivens.sound

import dev.hivens.sound.api.SoundClip
import dev.hivens.sound.api.SoundLoop
import dev.hivens.sound.api.SoundOut
import org.slf4j.LoggerFactory
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.LockSupport
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.tanh

/**
 * Every module's sounds as one stream: what [play] and [loop] start is mixed on a thread of the mixer's own into the
 * line [opener] opens, at [volume] and as quiet as the strongest of the reasons it was [quieten]ed for.
 *
 * The line is opened at the first sound and stopped after a second with nothing to hear. A sound started while the
 * mixer is silenced outright, or where no line can be opened, is dropped, never kept for later. A line that dies is
 * closed, and another is opened at the next sound, or at once for a loop that plays. Where none can be had it is asked
 * for again [askAgain] nanoseconds later: the sound server may be starting anew.
 */
class SoundMixer internal constructor(
    private val opener: PcmLineOpener,
    private val preferredRate: Int,
    private val threaded: Boolean,
    private val askAgain: Long = TimeUnit.SECONDS.toNanos(10),
) : SoundOut, AutoCloseable {

    /** A mixer playing through [opener], at [preferredRate] frames a second where the line takes it. */
    constructor(opener: PcmLineOpener, preferredRate: Int = 48_000) : this(opener, preferredRate, threaded = true)

    private val log = LoggerFactory.getLogger(SoundMixer::class.java)

    /** How loud everything is, from 0 to 1. It glides to a new value. */
    @Volatile
    var volume: Float = 1f
        set(value) {
            field = value.coerceIn(0f, 1f)
            wake()
        }

    private val quiet = ConcurrentHashMap<String, Float>()

    /**
     * Makes everything [factor] times as loud, from 0, silent, to 1, for [reason]: the window away, a game running,
     * music playing. The quietest reason holds. While silent, one-shot sounds are dropped and loops wait.
     */
    fun quieten(reason: String, factor: Float) {
        quiet[reason] = factor.coerceIn(0f, 1f)
        wake()
    }

    /** Takes back [quieten] for [reason]. */
    fun release(reason: String) {
        quiet.remove(reason)
        wake()
    }

    private val incoming = ConcurrentLinkedQueue<Voice>()

    @Volatile
    private var closed = false

    /** Until when no line is asked for, in [System.nanoTime], or null while one may be. */
    @Volatile
    private var refusedUntil: Long? = null

    /** Whether what opens a line cannot be loaded here, which asking again does not change. */
    @Volatile
    private var never = false

    private val unavailable: Boolean get() = never || (refusedUntil?.let { it - System.nanoTime() > 0 } ?: false)

    @Volatile
    private var thread: Thread? = null
    private val starting = Any()

    override fun play(clip: SoundClip, gain: Float, pan: Float, pitch: Float) {
        if (closed || unavailable || target() <= 0f || gain <= 0f || pitch <= 0f) return
        enqueue(Voice(clip, gain, pan, pitch, looping = false))
    }

    override fun loop(clip: SoundClip, gain: Float, pan: Float): SoundLoop {
        if (closed || unavailable) return SoundLoop.Silent
        return Voice(clip, gain, pan, 1f, looping = true).also(::enqueue)
    }

    override fun close() {
        closed = true
        wake()
        thread?.join(1_000)
    }

    private fun enqueue(voice: Voice) {
        incoming.add(voice)
        if (thread == null && threaded) {
            synchronized(starting) {
                if (thread == null && !closed) {
                    thread = Thread(::run, "nexira-sound").apply {
                        isDaemon = true
                        start()
                    }
                }
            }
        }
        wake()
    }

    private fun wake() {
        thread?.let(LockSupport::unpark)
    }

    /** What the person and the hushing reasons let through now. */
    private fun target(): Float = volume * (quiet.values.minOrNull() ?: 1f)

    // Below: the mixer's own thread, which alone touches what follows.

    private val voices = ArrayList<Voice>()
    private var rate = preferredRate
    private var master = 0f
    private var glide = glideFor(preferredRate)

    private fun run() {
        var line: PcmLine? = null
        val block = FloatArray(BLOCK * 2)
        var quietFrames = 0L
        var written = 0L
        try {
            while (!closed) {
                drain()
                if (idle(quietFrames)) {
                    line?.pause()
                    while (!closed && idle(quietFrames)) {
                        LockSupport.parkNanos(this, TimeUnit.SECONDS.toNanos(1))
                        drain()
                    }
                    if (closed) break
                    line?.resume()
                    quietFrames = 0
                }
                if (line == null) {
                    line = openLine()
                    if (line == null) {
                        if (!waitForALine()) return
                        continue
                    }
                    master = target()
                    written = 0L
                }
                quietFrames = if (render(block, BLOCK)) 0 else quietFrames + BLOCK
                try {
                    line.write(block, BLOCK)
                    written += BLOCK
                } catch (e: Exception) {
                    // The output closing under a sound as the launcher exits ends here too, so no stack.
                    log.warn("The sound line failed, another is opened at the next sound: {}", e.toString())
                    line.close()
                    line = null
                    voices.removeAll { !it.looping }
                    // One that dies as it is opened would be opened again without a pause.
                    if (written < rate && !waitForALine()) return
                }
            }
        } finally {
            line?.close()
            synchronized(starting) { thread = null }
        }
    }

    /** Drops what there is to play but the loops, and waits until a line may be asked for again. False where nothing is left to wait with. */
    private fun waitForALine(): Boolean {
        val until = System.nanoTime() + askAgain
        refusedUntil = until
        drain()
        voices.removeAll { never || !it.looping }
        while (!closed && voices.isNotEmpty()) {
            val left = until - System.nanoTime()
            if (left <= 0) return true
            LockSupport.parkNanos(this, left)
            voices.removeAll { it.given() }
        }
        return false
    }

    private fun openLine(): PcmLine? {
        val line = try {
            opener.open(preferredRate)
        } catch (e: Exception) {
            log.warn("No line for sounds, the launcher is silent until there is one: {}", e.toString())
            null
        } catch (e: LinkageError) {
            log.warn("No line for sounds, the launcher stays silent", e)
            never = true
            null
        }
        if (line != null) {
            rate = line.rate
            glide = glideFor(rate)
        }
        return line
    }

    /**
     * Whether the line may stop: nothing new, and either nothing heard for a second with every loop let through
     * nothing, or everything silenced and faded out.
     */
    private fun idle(quietFrames: Long): Boolean =
        incoming.isEmpty() && (voices.all { it.waiting() } && quietFrames >= rate || target() <= 0f && master < SILENCE)

    private fun drain() {
        while (true) {
            val voice = incoming.poll() ?: break
            if (voices.size >= MAX_VOICES) {
                // The oldest one-shot gives way. Where every voice is a loop, the new sound is the one dropped.
                val oldest = voices.indexOfFirst { !it.looping }
                if (oldest < 0) continue
                voices.removeAt(oldest)
            }
            voices.add(voice)
        }
    }

    /**
     * Mixes [frames] frames into [out], left then right, and answers whether anything was heard. Called by the mixer's
     * thread, and by tests in its place.
     */
    internal fun render(out: FloatArray, frames: Int): Boolean {
        drain()
        out.fill(0f, 0, frames * 2)
        val iterator = voices.iterator()
        while (iterator.hasNext()) {
            val voice = iterator.next()
            voice.mixInto(out, frames, rate, glide)
            if (voice.finished) iterator.remove()
        }
        val goal = target()
        var loudest = 0f
        for (i in 0 until frames) {
            master += (goal - master) * glide
            val left = limit(out[2 * i] * master)
            val right = limit(out[2 * i + 1] * master)
            out[2 * i] = left
            out[2 * i + 1] = right
            loudest = maxOf(loudest, abs(left), abs(right))
        }
        return loudest > SILENCE
    }

    /** Sets the gain the stream starts at, as the thread does when it opens a line. For tests rendering in its place. */
    internal fun settle() {
        master = target()
    }

    /** One clip playing: once, or round and round as a [SoundLoop]. */
    private inner class Voice(
        private val clip: SoundClip,
        gain: Float,
        pan: Float,
        private val pitch: Float,
        val looping: Boolean,
    ) : SoundLoop {
        @Volatile
        override var gain: Float = gain.coerceAtLeast(0f)
            set(value) {
                val was = field
                field = value.coerceAtLeast(0f)
                if (was <= 0f && field > 0f) wake()
            }

        @Volatile
        override var pan: Float = pan.coerceIn(-1f, 1f)
            set(value) {
                field = value.coerceIn(-1f, 1f)
            }

        @Volatile
        private var closing = false

        // A one-shot starts at its gain, so its attack is the clip's own. A loop fades in.
        private var nowGain = if (looping) 0f else this.gain
        private var nowPan = this.pan
        private var position = 0.0

        var finished = false
            private set

        override fun close() {
            closing = true
        }

        /** A loop whose owner is done with it. */
        fun given(): Boolean = closing

        /** A loop let through nothing just now, which an idle line may wait out. */
        fun waiting(): Boolean = looping && (closing || gain <= 0f) && nowGain < SILENCE

        fun mixInto(out: FloatArray, frames: Int, rate: Int, glide: Float) {
            val step = clip.rate.toDouble() / rate * pitch
            val last = clip.frames
            if (last == 0 || closing && nowGain < SILENCE) {
                finished = true
                return
            }
            val stereo = clip.channels == 2
            for (i in 0 until frames) {
                if (looping) nowGain += ((if (closing) 0f else gain) - nowGain) * glide
                nowPan += (pan - nowPan) * glide
                if (position >= last) {
                    if (!looping) {
                        finished = true
                        return
                    }
                    position -= last
                }
                val at = position.toInt()
                val frac = (position - at).toFloat()
                val next = if (at + 1 < last) at + 1 else if (looping) 0 else at
                val left: Float
                val right: Float
                if (stereo) {
                    left = clip[2 * at] + (clip[2 * next] - clip[2 * at]) * frac
                    right = clip[2 * at + 1] + (clip[2 * next + 1] - clip[2 * at + 1]) * frac
                } else {
                    left = clip[at] + (clip[next] - clip[at]) * frac
                    right = left
                }
                // Full in the middle, the far side fading away as it moves to one side.
                out[2 * i] += left * nowGain * minOf(1f, 1f - nowPan)
                out[2 * i + 1] += right * nowGain * minOf(1f, 1f + nowPan)
                position += step
            }
            if (closing && nowGain < SILENCE) finished = true
        }
    }

    private companion object {
        /** Frames mixed at a time: about five milliseconds. */
        const val BLOCK = 256
        const val MAX_VOICES = 48

        /** Quieter than this is heard as nothing. */
        const val SILENCE = 1e-4f

        /** Below it the stream passes untouched. */
        const val KNEE = 0.8f

        /** What the loudest stream is bent towards, short of full scale. */
        const val CEILING = 0.98f

        /** What a gain moves towards its goal each frame, so it gets there in about thirty milliseconds. */
        fun glideFor(rate: Int): Float = (1.0 - exp(-1.0 / (0.03 * rate))).toFloat()

        /** Lets the stream through up to the knee and bends what is louder under the ceiling, so many sounds at once never clip. */
        fun limit(x: Float): Float {
            val size = abs(x)
            if (size <= KNEE) return x
            val bent = KNEE + (CEILING - KNEE) * tanh((size - KNEE) / (CEILING - KNEE))
            return if (x < 0f) -bent else bent
        }
    }
}

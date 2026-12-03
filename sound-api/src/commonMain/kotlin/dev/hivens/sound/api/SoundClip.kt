package dev.hivens.sound.api

/**
 * A sound as samples: [frames] frames at [rate] frames a second, each [channels] samples wide, one for a mono clip
 * and left then right for a stereo one, every sample between -1 and 1.
 *
 * Never changed once made: the samples handed in are copied, so a clip can be played by any number of voices at once
 * and kept for as long as its module likes.
 */
class SoundClip(
    /** Frames a second. */
    val rate: Int,
    /** Samples in a frame: 1 or 2. */
    val channels: Int,
    samples: FloatArray,
) {
    init {
        require(rate > 0) { "a clip's rate must be positive, was $rate" }
        require(channels == 1 || channels == 2) { "a clip is mono or stereo, was $channels channels" }
        require(samples.size % channels == 0) { "${samples.size} samples are not whole frames of $channels" }
    }

    private val samples: FloatArray = samples.copyOf()

    /** How many frames the clip holds. */
    val frames: Int get() = samples.size / channels

    /** How long it plays, in seconds, at its own rate. */
    val seconds: Double get() = frames.toDouble() / rate

    /** The sample at [index] of the interleaved samples: frame `index / channels`, channel `index % channels`. */
    operator fun get(index: Int): Float = samples[index]

    override fun toString(): String = "SoundClip($frames frames at $rate Hz, $channels channel${if (channels == 1) "" else "s"})"

    companion object {
        /** A mono clip of [samples] at [rate]. */
        fun mono(rate: Int, samples: FloatArray): SoundClip = SoundClip(rate, 1, samples)

        /**
         * The clip a WAV file holds: integer samples 8, 16, 24 or 32 bits wide or float ones 32 or 64 bits wide, mono or
         * stereo, the extensible header included.
         *
         * @throws IllegalArgumentException where [bytes] are not such a file.
         */
        fun wav(bytes: ByteArray): SoundClip = Wav.read(bytes)
    }
}

/** Reads the RIFF WAVE files [SoundClip.wav] takes. */
private object Wav {
    private const val PCM = 1
    private const val FLOAT = 3
    private const val EXTENSIBLE = 0xFFFE

    fun read(bytes: ByteArray): SoundClip {
        require(bytes.size >= 12 && text(bytes, 0) == "RIFF" && text(bytes, 8) == "WAVE") { "not a RIFF WAVE file" }
        var format = -1
        var channels = 0
        var rate = 0
        var bits = 0
        var data: IntRange? = null
        var at = 12
        while (at + 8 <= bytes.size) {
            val id = text(bytes, at)
            val size = int32(bytes, at + 4)
            val body = at + 8
            require(size >= 0 && body + size <= bytes.size || id == "data") { "chunk $id runs past the end of the file" }
            when (id) {
                "fmt " -> {
                    require(size >= 16) { "the fmt chunk is $size bytes, short of 16" }
                    format = int16(bytes, body)
                    channels = int16(bytes, body + 2)
                    rate = int32(bytes, body + 4)
                    bits = int16(bytes, body + 14)
                    // The extensible header names the real format in the first two bytes of its sub-format.
                    if (format == EXTENSIBLE) {
                        require(size >= 26) { "an extensible fmt chunk is $size bytes, short of 26" }
                        format = int16(bytes, body + 24)
                    }
                }
                // A writer that streamed the file may leave the data size too large: what is there is taken.
                "data" -> data = body until minOf(bytes.size, body + size.coerceAtLeast(0))
            }
            at = body + size + (size and 1)
            if (data != null && format >= 0) break
        }
        require(format >= 0) { "no fmt chunk" }
        val range = requireNotNull(data) { "no data chunk" }
        require(channels == 1 || channels == 2) { "$channels channels, and a clip is mono or stereo" }
        require(rate > 0) { "a rate of $rate" }
        val width = bits / 8
        require(
            format == PCM && bits in setOf(8, 16, 24, 32) || format == FLOAT && bits in setOf(32, 64),
        ) { "format $format at $bits bits is neither integer PCM nor float" }
        val count = (range.last - range.first + 1) / (width * channels) * channels
        val samples = FloatArray(count)
        for (i in 0 until count) {
            val p = range.first + i * width
            samples[i] = when {
                format == FLOAT && bits == 32 -> Float.fromBits(int32(bytes, p))
                format == FLOAT -> Double.fromBits(int64(bytes, p)).toFloat()
                bits == 8 -> ((bytes[p].toInt() and 0xFF) - 128) / 128f
                bits == 16 -> int16(bytes, p).toShort() / 32768f
                bits == 24 -> ((int16(bytes, p) or (bytes[p + 2].toInt() shl 16)) shl 8 shr 8) / 8388608f
                else -> int32(bytes, p) / 2147483648f
            }.coerceIn(-1f, 1f)
        }
        return SoundClip(rate, channels, samples)
    }

    private fun text(b: ByteArray, at: Int): String = if (at + 4 > b.size) "" else CharArray(4) { (b[at + it].toInt() and 0xFF).toChar() }.concatToString()

    private fun int16(b: ByteArray, at: Int): Int = (b[at].toInt() and 0xFF) or ((b[at + 1].toInt() and 0xFF) shl 8)

    private fun int32(b: ByteArray, at: Int): Int = int16(b, at) or (int16(b, at + 2) shl 16)

    private fun int64(b: ByteArray, at: Int): Long = (int32(b, at).toLong() and 0xFFFFFFFFL) or (int32(b, at + 4).toLong() shl 32)
}

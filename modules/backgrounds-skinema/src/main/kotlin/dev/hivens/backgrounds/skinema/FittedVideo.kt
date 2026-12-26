package dev.hivens.backgrounds.skinema

import dev.hivens.raster.api.Raster
import dev.hivens.raster.api.RasterSize
import dev.hivens.raster.api.Rasters
import dev.hivens.raster.api.turned
import dev.hivens.skinema.audio.PcmFormat
import dev.hivens.skinema.encode.AudioEncodeConfig
import dev.hivens.skinema.encode.MediaWriter
import dev.hivens.skinema.encode.VideoEncodeConfig
import dev.hivens.skinema.libav.AudioDecoder
import dev.hivens.skinema.libav.LibavException
import dev.hivens.skinema.libav.VideoDecoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.slf4j.LoggerFactory
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

private val log = LoggerFactory.getLogger("dev.hivens.backgrounds.skinema.FittedVideo")

/** The GPU's first, then software. A bundle with neither leaves the video as it is. */
internal val ENCODERS = listOf("h264_vaapi", "libx264")

/** What the sound is written in, the one an mp4 plays everywhere. */
private const val SOUND_CODEC = "aac"

/** S16LE stereo, what the decoder gives and the writer takes. */
private const val BYTES_PER_SAMPLE = 4
private const val NANOS_PER_SECOND = 1_000_000_000L

/** A hint for the encoder's rate alone. Every frame carries its own time. */
private const val FPS_HINT = 30

/**
 * [file] made no taller than [maxHeight] into [folder], once: a video of 4K on a smaller screen costs four times as much at
 * every frame for a picture the screen shrinks anyway. [file] itself where it fits or no encoder takes it, its sound included.
 *
 * Stops at the next frame when cancelled and leaves nothing behind.
 */
internal suspend fun fittedVideo(file: Path, maxHeight: Int, folder: Path): Path = withContext(Dispatchers.IO) {
    if (maxHeight <= 0) return@withContext file
    val (stored, turn) = runCatching { VideoDecoder.open(file).use { decoder -> decoder.videoSize()?.let { it to decoder.rotationDegrees() } } }.getOrNull() ?: return@withContext file
    // A phone stores what it took upright on its side and says how to turn it. The copy is written as it is seen.
    val sideways = turn % 180 != 0
    val (width, height) = if (sideways) stored.second to stored.first else stored
    if (height <= maxHeight) return@withContext file
    val made = folder.resolve("${nameOf(file, maxHeight, turn)}.mp4")
    if (runCatching { Files.size(made) }.getOrDefault(0L) > 0L) return@withContext made

    Files.createDirectories(folder)
    // The encoders take even sides alone.
    val target = RasterSize((width.toLong() * maxHeight / height).toInt().even().coerceAtLeast(2), maxHeight.even())
    // The container is chosen by the extension, so the unfinished file has it too.
    val part = folder.resolve("${nameOf(file, maxHeight, turn)}.part.mp4")
    try {
        for (encoder in ENCODERS) {
            try {
                encode(file, part, encoder, target, turn)
                Files.move(part, made, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
                log.info("The wallpaper {} is made {}x{} by {}", file.fileName, target.width, target.height, encoder)
                return@withContext made
            } catch (e: LibavException) {
                log.debug("{} does not take {}, trying the next", encoder, file.fileName, e)
            }
        }
    } finally {
        val _ = runCatching { Files.deleteIfExists(part) }
    }
    log.warn("No encoder makes {} smaller, and it plays as it is", file.fileName)
    file
}

private suspend fun encode(file: Path, into: Path, encoder: String, target: RasterSize, turn: Int) {
    val codec = Rasters.found ?: throw LibavException("nothing scales a frame")
    val lying = if (turn % 180 != 0) RasterSize(target.height, target.width) else target
    val context = kotlinx.coroutines.currentCoroutineContext()
    VideoDecoder.open(file).use { decoder ->
        AudioDecoder.openOrNull(file).use { heard ->
            val sound = heard?.let(::Sound)
            val picture = VideoEncodeConfig(encoder, target.width, target.height, FPS_HINT)
            val made = sound?.rate?.let { MediaWriter.open(into, picture, AudioEncodeConfig(SOUND_CODEC, it)) } ?: MediaWriter.open(into, picture)
            made.use { writer ->
                while (true) {
                    context.ensureActive()
                    val frame = decoder.nextFrame() ?: break
                    // The muxer holds what comes ahead of the other stream, so the two are written side by side.
                    sound?.writeUntil(frame.ptsNanos, writer)
                    val scaled = codec.scaled(Raster(frame.width, frame.height, frame.rgba), lying) ?: throw LibavException("a frame is not scaled")
                    writer.writeFrame(scaled.turned(turn).pixels, frame.ptsNanos)
                }
                sound?.writeUntil(Long.MAX_VALUE, writer) { context.ensureActive() }
                writer.finish()
            }
        }
    }
}

/** The sound of a video on its way into the copy, one chunk ahead of what is written. */
private class Sound(private val decoder: AudioDecoder) {
    private var next: AudioDecoder.PcmChunk? = decoder.nextChunk()?.let { decoder.convertLastAs(PcmFormat.floor(it.sampleRate)) }

    /** The samples a second, or null where the video says it has sound and gives none. */
    val rate: Int? = next?.sampleRate

    /** The writer counts time by the samples it is given, so sound that begins after the picture is led in by silence. */
    private var lead = next?.ptsNanos?.coerceAtLeast(0L) ?: 0L

    fun writeUntil(ptsNanos: Long, writer: MediaWriter, step: () -> Unit = {}) {
        while (true) {
            val chunk = next?.takeIf { it.ptsNanos <= ptsNanos } ?: return
            step()
            if (lead > 0L) {
                writer.writeAudio(ByteArray((lead * chunk.sampleRate / NANOS_PER_SECOND).toInt() * BYTES_PER_SAMPLE))
                lead = 0L
            }
            writer.writeAudio(chunk.pcm.copyOf(chunk.byteCount))
            next = decoder.nextChunk()
        }
    }
}

private fun Int.even(): Int = this - this % 2

/**
 * By where the video is, when it was changed, the height and the turn, so one edited in place is made again, and one made lying on its side too.
 * The last letter is for the sound: a copy from before it was carried over is mute.
 */
private fun nameOf(file: Path, maxHeight: Int, turn: Int): String {
    val changed = runCatching { Files.getLastModifiedTime(file).toMillis() }.getOrDefault(0L)
    val digest = MessageDigest.getInstance("SHA-256").digest("${file.toAbsolutePath()}${changed}h$maxHeight${if (turn == 0) "" else "t$turn"}s".toByteArray())
    return digest.joinToString("") { "%02x".format(it) }.take(32)
}

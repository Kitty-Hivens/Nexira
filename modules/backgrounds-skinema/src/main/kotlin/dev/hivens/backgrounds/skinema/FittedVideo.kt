package dev.hivens.backgrounds.skinema

import dev.hivens.raster.api.Raster
import dev.hivens.raster.api.RasterSize
import dev.hivens.raster.api.Rasters
import dev.hivens.raster.api.turned
import dev.hivens.skinema.encode.MediaWriter
import dev.hivens.skinema.encode.VideoEncodeConfig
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

/** A hint for the encoder's rate alone. Every frame carries its own time. */
private const val FPS_HINT = 30

/**
 * [file] made no taller than [maxHeight] into [folder], once: a video of 4K on a smaller screen costs four times as much at
 * every frame for a picture the screen shrinks anyway. [file] itself where it fits or no encoder takes it.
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
        MediaWriter.open(into, VideoEncodeConfig(encoder, target.width, target.height, FPS_HINT)).use { writer ->
            while (true) {
                context.ensureActive()
                val frame = decoder.nextFrame() ?: break
                val scaled = codec.scaled(Raster(frame.width, frame.height, frame.rgba), lying) ?: throw LibavException("a frame is not scaled")
                writer.writeFrame(scaled.turned(turn).pixels, frame.ptsNanos)
            }
            writer.finish()
        }
    }
}

private fun Int.even(): Int = this - this % 2

/** By where the video is, when it was changed, the height and the turn, so one edited in place is made again, and one made lying on its side too. */
private fun nameOf(file: Path, maxHeight: Int, turn: Int): String {
    val changed = runCatching { Files.getLastModifiedTime(file).toMillis() }.getOrDefault(0L)
    val digest = MessageDigest.getInstance("SHA-256").digest("${file.toAbsolutePath()}${changed}h$maxHeight${if (turn == 0) "" else "t$turn"}".toByteArray())
    return digest.joinToString("") { "%02x".format(it) }.take(32)
}

package dev.hivens.video.skinema

import dev.hivens.audio.skinema.SkinemaGate
import dev.hivens.playback.api.PlaybackSource
import dev.hivens.raster.api.Raster
import dev.hivens.raster.api.turned
import dev.hivens.skinema.libav.HwAccel
import dev.hivens.skinema.libav.VideoDecoder
import dev.hivens.video.api.VideoStills
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.ensureActive
import org.slf4j.LoggerFactory
import java.util.concurrent.Executors

/** A decoder of its own on a thread of its own, which it belongs to from its opening to its close. */
internal class SkinemaStills(private val source: PlaybackSource) : VideoStills {
    private val thread = Executors.newSingleThreadExecutor { Thread(it, "skinema-stills").apply { isDaemon = true } }
    private val scope = CoroutineScope(thread.asCoroutineDispatcher())
    private var decoder: VideoDecoder? = null
    private var refused = false

    override suspend fun at(positionMs: Long, edge: Int): Raster? {
        val answer = scope.async { read(positionMs, edge) }
        return try {
            answer.await()
        } finally {
            answer.cancel()
        }
    }

    private fun CoroutineScope.read(positionMs: Long, edge: Int): Raster? = try {
        val decoder = decoder ?: opened()
        decoder?.let {
            it.seekTo(positionMs * 1_000_000L)
            ensureActive()
            it.nextFrame()?.let { frame -> reduced(frame.width, frame.height, frame.rgba, edge).turned(it.rotationDegrees()) }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        log.debug("No picture of {} at {} ms", source, positionMs, e)
        null
    }

    private fun opened(): VideoDecoder? {
        if (refused || !SkinemaGate.enabled) return null
        return try {
            when (source) {
                // One key frame at a time is as quick without the graphics card, and asking for the card is what takes a second.
                is PlaybackSource.File -> VideoDecoder.open(source.path, HwAccel.OFF)
            }.also { decoder = it }
        } catch (e: Exception) {
            // Sound alone too: whoever asks may not know that there is no picture.
            log.info("No pictures of {}: {}", source, e.toString())
            refuse()
        } catch (e: LinkageError) {
            // Natives that do not load fail as an Error.
            log.warn("No pictures of {}", source, e)
            refuse()
        }
    }

    private fun refuse(): VideoDecoder? {
        refused = true
        return null
    }

    override fun close() {
        scope.cancel()
        // After whatever it is at: the decoder is closed by the thread that opened it.
        val _ = runCatching {
            thread.execute {
                decoder?.close()
                decoder = null
            }
        }
        thread.shutdown()
    }

    private companion object {
        val log = LoggerFactory.getLogger(SkinemaStills::class.java)
    }
}

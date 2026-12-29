package dev.hivens.backgrounds.skinema

import dev.hivens.skinema.audio.PcmFormat
import dev.hivens.skinema.encode.AudioEncodeConfig
import dev.hivens.skinema.encode.MediaWriter
import dev.hivens.skinema.encode.VideoEncodeConfig
import dev.hivens.skinema.libav.AudioDecoder
import dev.hivens.skinema.libav.VideoDecoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Tag
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.deleteRecursively
import kotlin.io.path.name
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** A video made to fit, over the real decoder and encoder where this machine has them. */
@Tag("integration")
class FittedVideoTest {
    private val tmp = Files.createTempDirectory("fitted-video")
    private val folder = tmp.resolve("made")

    @OptIn(kotlin.io.path.ExperimentalPathApi::class)
    @AfterTest
    fun cleanup() = tmp.deleteRecursively()

    /** Made by the first encoder this machine has. The bundle brings one for the GPU alone, so a machine without one has none. */
    private fun video(frames: Int, width: Int = 320, height: Int = 640): Path {
        val file = tmp.resolve("video.mp4")
        val pixels = ByteArray(width * height * 4) { if (it % 4 == 3) -1 else 0x40 }
        val made = ENCODERS.any { encoder ->
            runCatching {
                MediaWriter.open(file, VideoEncodeConfig(encoder, width, height, 30)).use { writer ->
                    repeat(frames) { writer.writeFrame(pixels, it * 33_000_000L) }
                    writer.finish()
                }
            }.isSuccess
        }
        assumeTrue(made, "no encoder to make a video with")
        return file
    }

    private fun made(): List<String> = if (Files.isDirectory(folder)) Files.list(folder).use { all -> all.map { it.name }.toList() } else emptyList()

    @Test
    fun `a video that fits, and any while the screens are not known, stays as it is`() = runBlocking {
        val video = video(frames = 2)
        assertSame(video, fittedVideo(video, 640, folder))
        assertSame(video, fittedVideo(video, 0, folder))
        assertEquals(emptyList(), made())
    }

    @Test
    fun `a taller one is made to fit once, with even sides`() = runBlocking {
        val video = video(frames = 5)
        val fitted = fittedVideo(video, 321, folder)
        assumeTrue(fitted != video, "this bundle has no encoder for it")
        assertEquals(160 to 320, VideoDecoder.open(fitted).use { it.videoSize() })
        assertEquals(listOf(fitted.name), made(), "nothing unfinished is left")
        assertEquals(fitted, fittedVideo(video, 321, folder))
        assertNotEquals(fitted, fittedVideo(video, 200, folder))
    }

    @Test
    fun `the sound of a video goes into the one made of it`() = runBlocking {
        val file = tmp.resolve("loud.mp4")
        val pixels = ByteArray(320 * 640 * 4) { if (it % 4 == 3) -1 else 0x40 }
        val made = ENCODERS.any { encoder ->
            runCatching {
                MediaWriter.open(file, VideoEncodeConfig(encoder, 320, 640, 30), AudioEncodeConfig("aac", RATE)).use { writer ->
                    repeat(30) { at ->
                        writer.writeFrame(pixels, at * 33_000_000L)
                        writer.writeAudio(tone(RATE / 30))
                    }
                    writer.finish()
                }
            }.isSuccess
        }
        assumeTrue(made, "no encoder to make a video with")

        val fitted = fittedVideo(file, 320, folder)

        assumeTrue(fitted != file, "this bundle has no encoder for it")
        val (samples, loudest) = heard(fitted)
        assertTrue(samples in RATE * 9 / 10..RATE * 11 / 10, "a second of sound stays one, there are $samples samples")
        assertTrue(loudest > 4_000, "it is the tone and not silence, the loudest sample is $loudest")
    }

    /** A tone of 440 Hz in S16LE stereo. */
    private fun tone(samples: Int): ByteArray {
        val bytes = ByteBuffer.allocate(samples * 4).order(ByteOrder.LITTLE_ENDIAN)
        repeat(samples) { at ->
            val level = (sin(at * 2 * PI * 440 / RATE) * 12_000).toInt().toShort()
            bytes.putShort(level).putShort(level)
        }
        return bytes.array()
    }

    /** How many samples a file has, and the loudest of them. */
    private fun heard(file: Path): Pair<Int, Int> = assertNotNull(AudioDecoder.openOrNull(file), "it has sound").use { decoder ->
        var samples = 0
        var loudest = 0
        var chunk = decoder.nextChunk()?.let { decoder.convertLastAs(PcmFormat.floor(it.sampleRate)) }
        while (chunk != null) {
            val shorts = ByteBuffer.wrap(chunk.pcm, 0, chunk.byteCount).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
            samples += chunk.byteCount / 4
            while (shorts.hasRemaining()) loudest = maxOf(loudest, abs(shorts.get().toInt()))
            chunk = decoder.nextChunk()
        }
        samples to loudest
    }

    @Test
    fun `stopped, it leaves nothing behind`() = runBlocking {
        val video = video(frames = 1_500)
        val making = launch(Dispatchers.IO) { val _ = fittedVideo(video, 480, folder) }
        delay(300)
        withTimeout(10_000) { making.cancelAndJoin() }
        assertEquals(emptyList(), made().filter { ".part" in it })
    }

    private companion object {
        const val RATE = 48_000
    }
}

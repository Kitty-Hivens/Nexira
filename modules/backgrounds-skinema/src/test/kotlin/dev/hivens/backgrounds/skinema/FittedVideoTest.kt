package dev.hivens.backgrounds.skinema

import dev.hivens.skinema.encode.MediaWriter
import dev.hivens.skinema.encode.VideoEncodeConfig
import dev.hivens.skinema.libav.VideoDecoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.Assumptions.assumeTrue
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.deleteRecursively
import kotlin.io.path.name
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertSame

/** A video made to fit, over the real decoder and encoder where this machine has them. */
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
    fun `stopped, it leaves nothing behind`() = runBlocking {
        val video = video(frames = 1_500)
        val making = launch(Dispatchers.IO) { val _ = fittedVideo(video, 480, folder) }
        delay(300)
        withTimeout(10_000) { making.cancelAndJoin() }
        assertEquals(emptyList(), made().filter { ".part" in it })
    }
}

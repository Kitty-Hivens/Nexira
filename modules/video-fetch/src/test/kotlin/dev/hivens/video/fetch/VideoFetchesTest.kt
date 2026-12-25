package dev.hivens.video.fetch

import dev.hivens.module.api.TakenContribution
import dev.hivens.services.LevelServices
import dev.hivens.video.fetch.api.VideoFetch
import dev.hivens.video.fetch.api.VideoFetcher
import dev.hivens.video.fetch.api.VideoTarget
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.atomic.AtomicInteger
import kotlin.io.path.deleteExisting
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class VideoFetchesTest {
    private val folder = Files.createTempDirectory("videos")
    private val scope = CoroutineScope(Dispatchers.IO)
    private val asked = AtomicInteger()

    @AfterTest
    fun close() = scope.cancel()

    private fun fetches(maxBytes: Long = 1_000, bring: suspend (VideoTarget) -> Path) = VideoFetches(folder, scope, maxBytes) { url ->
        TakenContribution<VideoFetcher>(
            "test",
            object : VideoFetcher {
                override val id = "test"
                override val label = "test"
                override fun takes(url: String) = true
                override suspend fun fetch(url: String, target: VideoTarget, services: LevelServices, report: (VideoFetch.Running) -> Unit): Path {
                    asked.incrementAndGet()
                    return bring(target)
                }
            },
        ).takeUnless { url.startsWith("nobody:") }
    }

    private fun VideoFetches.settled(url: String): VideoFetch = runBlocking {
        withTimeout(10_000) { all.first { it[url] != null && it[url] !is VideoFetch.Running }.getValue(url) }
    }

    private fun VideoTarget.write(content: String): Path = file("mp4").also { it.writeText(content) }

    @Test
    fun `a video is fetched once and found the next time`() {
        val fetches = fetches { it.write("video") }
        fetches.fetch(URL)
        val file = assertIs<VideoFetch.Ready>(fetches.settled(URL)).file
        assertEquals("video", file.readText())
        // Another start of the launcher, which knows the file by the address alone.
        val again = fetches { error("it is there") }
        again.fetch(URL)
        assertEquals(VideoFetch.Ready(file), again.settled(URL))
        assertEquals(1, asked.get())
    }

    @Test
    fun `many who ask at once share one fetch`() {
        val gate = CompletableDeferred<Unit>()
        val fetches = fetches { gate.await(); it.write("video") }
        repeat(5) { fetches.fetch(URL) }
        gate.complete(Unit)
        assertIs<VideoFetch.Ready>(fetches.settled(URL))
        assertEquals(1, asked.get())
    }

    @Test
    fun `one that was stopped says so, and starts again when asked`() {
        val stopping = AtomicInteger()
        val fetches = fetches { target -> if (asked.get() == 1) try { awaitCancellation() } finally { stopping.incrementAndGet() } else target.write("video") }
        fetches.fetch(URL)
        while (asked.get() == 0) Thread.sleep(5)
        fetches.stop(URL)
        assertEquals(VideoFetch.Stopped, fetches.all.value[URL])
        fetches.fetch(URL)
        assertIs<VideoFetch.Ready>(fetches.settled(URL))
        assertEquals(1, stopping.get(), "the first had let go before the second began")
    }

    @Test
    fun `a failure is a state, and asking again tries again`() {
        val fetches = fetches { if (asked.get() == 1) throw IOException("no route") else it.write("video") }
        fetches.fetch(URL)
        assertEquals("no route", assertIs<VideoFetch.Failed>(fetches.settled(URL)).cause.message)
        fetches.fetch(URL)
        assertIs<VideoFetch.Ready>(fetches.settled(URL))
    }

    @Test
    fun `an empty answer is a failure and leaves nothing behind`() {
        val fetches = fetches { it.write("") }
        fetches.fetch(URL)
        assertIs<VideoFetch.Failed>(fetches.settled(URL))
        assertTrue(folder.listDirectoryEntries().isEmpty())
    }

    @Test
    fun `an address nobody takes is elsewhere`() {
        val fetches = fetches { it.write("video") }
        fetches.fetch("nobody:1")
        assertEquals(VideoFetch.Elsewhere, fetches.settled("nobody:1"))
    }

    @Test
    fun `over the limit the longest unwatched goes, and never the one just fetched or one still coming`() {
        val fetches = fetches(maxBytes = 10) { it.write("0123456") }
        val coming = folder.resolve("other.mp4.part").also { it.writeText("0123456789") }
        fetches.fetch("https://example.com/a.mp4")
        val first = assertIs<VideoFetch.Ready>(fetches.settled("https://example.com/a.mp4")).file
        fetches.fetch("https://example.com/b.mp4")
        val second = assertIs<VideoFetch.Ready>(fetches.settled("https://example.com/b.mp4")).file
        assertEquals(setOf(second, coming), folder.listDirectoryEntries().toSet())
        assertTrue(Files.notExists(first))
    }

    @Test
    fun `asking for one that is there does not take it from whoever watches`() {
        val fetches = fetches { it.write("video") }
        fetches.fetch(URL)
        val ready = fetches.settled(URL)
        fetches.fetch(URL)
        assertEquals(ready, fetches.all.value[URL])
    }

    @Test
    fun `a video deleted since is fetched again`() {
        val fetches = fetches { it.write("video") }
        fetches.fetch(URL)
        assertIs<VideoFetch.Ready>(fetches.settled(URL)).file.deleteExisting()
        fetches.fetch(URL)
        assertIs<VideoFetch.Ready>(fetches.settled(URL))
        assertEquals(2, asked.get())
    }

    private companion object {
        const val URL = "https://example.com/a.mp4"
    }
}

package dev.hivens.video.fetch

import dev.hivens.module.api.TakenContribution
import dev.hivens.services.LevelServices
import dev.hivens.video.fetch.api.VideoAbout
import dev.hivens.video.fetch.api.VideoFetch
import dev.hivens.video.fetch.api.VideoFetcher
import dev.hivens.video.fetch.api.VideoQuality
import dev.hivens.video.fetch.api.VideoTarget
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.FileTime
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicInteger
import kotlin.io.path.deleteExisting
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class VideoFetchesTest {
    private val folder = Files.createTempDirectory("videos")
    private val scope = CoroutineScope(Dispatchers.IO)
    private val asked = AtomicInteger()
    private val read = AtomicInteger()
    private var dependsOn: String? = null

    @AfterTest
    fun close() = scope.cancel()

    private val wanted = object : WantedQuality {
        override var lines = 1080
    }

    private fun fetches(maxBytes: Long = 1_000, about: VideoAbout = VideoAbout(), bring: suspend (VideoTarget) -> Path) = telling(maxBytes, { about }, bring)

    private fun telling(maxBytes: Long = 1_000, page: () -> VideoAbout, bring: suspend (VideoTarget) -> Path) = VideoFetches(folder, scope, maxBytes, wanted) { url ->
        TakenContribution<VideoFetcher>(
            "test",
            object : VideoFetcher {
                override val id = "test"
                override val label = "test"
                override fun takes(url: String) = true
                override suspend fun dependsOn(services: LevelServices) = dependsOn
                override suspend fun about(url: String, services: LevelServices, report: (VideoFetch.Running) -> Unit) = page().also { read.incrementAndGet() }
                override suspend fun fetch(url: String, quality: Int?, target: VideoTarget, services: LevelServices, report: (VideoFetch.Running) -> Unit): Path {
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
        val gate = CompletableDeferred<Unit>()
        val fetches = fetches(maxBytes = 10) { target ->
            if (target.name == nameOf(COMING)) {
                target.folder.resolve("${target.name}.mp4.part").writeText("0123456789")
                gate.await()
            }
            target.write("0123456")
        }
        fetches.fetch(COMING)
        val coming = folder.resolve("${nameOf(COMING)}.mp4.part")
        while (Files.notExists(coming) || Files.size(coming) == 0L) Thread.sleep(5)
        val first = fetches.fetched("https://example.com/a.mp4")
        val second = fetches.fetched("https://example.com/b.mp4")
        assertEquals(setOf(second, coming), folder.listDirectoryEntries().toSet())
        assertTrue(Files.notExists(first))
        gate.complete(Unit)
    }

    @Test
    fun `what a fetch left behind is counted and goes in its turn`() {
        val fetches = fetches(maxBytes = 20) { target ->
            if (asked.get() == 1) {
                target.folder.resolve("${target.name}.f399.mp4.part").writeText("0123456789")
                throw IOException("no route")
            }
            target.write("0123456")
        }
        fetches.fetch(URL)
        assertIs<VideoFetch.Failed>(fetches.settled(URL))
        val left = folder.listDirectoryEntries().single().aged(hours = 2)
        val second = fetches.fetched("https://example.com/b.mp4").aged(hours = 1)
        assertTrue(Files.exists(left), "there is room for it")
        val third = fetches.fetched("https://example.com/c.mp4")
        assertEquals(setOf(second, third), folder.listDirectoryEntries().toSet())
    }

    @Test
    fun `a fetch that ends with nothing keeps what it goes on from, and makes room for it`() {
        val fetches = fetches(maxBytes = 10) { target ->
            if (asked.get() == 1) return@fetches target.write("0123456")
            target.folder.resolve("${target.name}.mp4.part").writeText("0123456789ab")
            throw IOException("no route")
        }
        val first = fetches.fetched(URL)
        fetches.fetch(COMING)
        assertIs<VideoFetch.Failed>(fetches.settled(COMING))
        assertTrue(Files.notExists(first))
        assertEquals("${nameOf(COMING)}.mp4.part", folder.listDirectoryEntries().single().fileName.toString())
    }

    @Test
    fun `asked for again it is watched now, and another goes before it`() {
        val fetches = fetches(maxBytes = 15) { it.write("0123456") }
        val first = fetches.fetched("https://example.com/a.mp4").aged(hours = 2)
        val second = fetches.fetched("https://example.com/b.mp4").aged(hours = 1)
        fetches.fetch("https://example.com/a.mp4")
        val third = fetches.fetched("https://example.com/c.mp4")
        assertEquals(setOf(first, third), folder.listDirectoryEntries().toSet(), "$second is the longest unwatched")
    }

    @Test
    fun `one that somebody holds stays, however old, until the last of them lets go`() {
        val fetches = fetches(maxBytes = 10) { it.write("0123456") }
        val a = "https://example.com/a.mp4"
        repeat(2) { fetches.hold(a) }
        val first = fetches.fetched(a).aged(hours = 2)
        val second = fetches.fetched("https://example.com/b.mp4").aged(hours = 1)
        fetches.release(a)
        val third = fetches.fetched("https://example.com/c.mp4").aged(hours = 1)
        assertEquals(setOf(first, third), folder.listDirectoryEntries().toSet(), "$second went before the older one that is held")
        fetches.release(a)
        assertTrue(Files.getLastModifiedTime(first) > Files.getLastModifiedTime(third), "it was watched until now")
        val fourth = fetches.fetched("https://example.com/d.mp4")
        assertEquals(setOf(fourth), folder.listDirectoryEntries().toSet())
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

    @Test
    fun `it is fetched again though the fetch that brought it is still ending`() {
        val fetches = fetches { it.write("video") }
        val again = CompletableDeferred<Unit>()
        // Unconfined, so this runs on the thread that says the video is there, before its fetch has ended.
        scope.launch(Dispatchers.Unconfined) {
            assertIs<VideoFetch.Ready>(fetches.all.first { it[URL] is VideoFetch.Ready }[URL]).file.deleteExisting()
            fetches.fetch(URL)
            again.complete(Unit)
        }
        fetches.fetch(URL)
        runBlocking { withTimeout(10_000) { again.await() } }
        assertIs<VideoFetch.Ready>(fetches.settled(URL))
        assertEquals(2, asked.get())
    }

    @Test
    fun `it comes in the quality that is wanted, or the nearest there is under it, and is called what its page says`() {
        val fetches = fetches(about = PAGE) { it.write(it.name.substringAfter('-')) }
        fetches.fetch(URL)
        val ready = assertIs<VideoFetch.Ready>(fetches.settled(URL))
        assertEquals("1080" to 1080, ready.file.readText() to ready.quality)
        assertEquals(PAGE, fetches.about.value[URL])
        // Another start: neither the video nor its page is asked for again.
        val again = fetches(about = PAGE) { error("it is there") }
        again.fetch(URL)
        assertEquals(ready, again.settled(URL))
        assertEquals(PAGE, again.about.value[URL])
        assertEquals(1, read.get())
        assertEquals(listOf(360, 720, 720, 2160, 360), listOf(360, 720, 900, 9000, 1).map { listOf(2160, 1080, 720, 360).minus(if (it == 900) 1080 else 0).nearestTo(it) })
    }

    @Test
    fun `another quality takes the place of the one there once it has come, and is wanted from then on`() {
        val gate = CompletableDeferred<Unit>()
        val fetches = fetches(about = PAGE) { if (it.name.endsWith("-2160")) gate.await(); it.write(it.name) }
        fetches.fetch(URL)
        val first = assertIs<VideoFetch.Ready>(fetches.settled(URL))
        fetches.choose(VideoQuality(URL, 2160))
        val between = assertIs<VideoFetch.Ready>(fetches.all.value[URL])
        assertEquals(first.file to first.quality, between.file to between.quality)
        assertIs<VideoFetch.Running>(between.next)
        gate.complete(Unit)
        val second = runBlocking { withTimeout(10_000) { fetches.all.first { (it[URL] as? VideoFetch.Ready)?.quality == 2160 }[URL] } }
        assertNull(assertIs<VideoFetch.Ready>(second).next)
        assertEquals(2160, wanted.lines)
        assertTrue(Files.exists(first.file), "going back asks for nothing")
        fetches.choose(VideoQuality(URL, 1080))
        assertEquals(first, runBlocking { withTimeout(10_000) { fetches.all.first { (it[URL] as? VideoFetch.Ready)?.quality == 1080 }[URL] } })
        assertEquals(2, asked.get())
    }

    @Test
    fun `where another quality does not come, or is called off, the one there stays`() {
        val fetches = fetches(about = PAGE) { target ->
            when (target.name.substringAfter('-')) {
                "2160" -> throw IOException("no route")
                "720" -> awaitCancellation()
                else -> target.write("video")
            }
        }
        fetches.fetch(URL)
        val first = fetches.settled(URL)
        fetches.choose(VideoQuality(URL, 2160))
        runBlocking { withTimeout(10_000) { fetches.all.first { it[URL] == first } } }
        fetches.choose(VideoQuality(URL, 720))
        while (asked.get() < 3) Thread.sleep(5)
        fetches.stop(URL)
        assertEquals(first, fetches.all.value[URL])
        fetches.choose(VideoQuality(URL, 720))
        fetches.choose(VideoQuality(URL, 1080))
        assertEquals(first, fetches.all.value[URL], "chosen again, the one there is the one")
    }

    @Test
    fun `what is said of a video goes with the last of its files`() {
        val fetches = fetches(maxBytes = 10, about = PAGE) { it.write("0123456") }
        fetches.fetch("https://example.com/a")
        assertIs<VideoFetch.Ready>(fetches.settled("https://example.com/a"))
        fetches.fetch("https://example.com/b")
        assertIs<VideoFetch.Ready>(fetches.settled("https://example.com/b"))
        assertEquals(1, folder.listDirectoryEntries("*.about.json").size)
        assertEquals(1, folder.listDirectoryEntries("*.mp4").size)
    }

    @Test
    fun `what is said of a video still on its way stays as another one arrives`() {
        val gate = CompletableDeferred<Unit>()
        val fetches = fetches(about = PAGE) { if (it.name.startsWith(nameOf(COMING))) gate.await(); it.write("video") }
        fetches.fetch(COMING)
        while (asked.get() == 0) Thread.sleep(5)
        val _ = fetches.fetched(URL)
        assertTrue(Files.exists(folder.resolve("${nameOf(COMING)}.about.json")))
        gate.complete(Unit)
        assertIs<VideoFetch.Ready>(fetches.settled(COMING))
    }

    @Test
    fun `a page is asked again once what its answer depended on has changed, and the kept answer stands while it cannot be read`() {
        val _ = fetches(about = PAGE.copy(qualities = listOf(360))) { it.write("small") }.fetched(URL)
        dependsOn = "ffmpeg"
        // With no network the video that is there is found by what was kept.
        val offline = telling(page = { throw IOException("no route") }) { error("it is there") }
        assertEquals("small", offline.fetched(URL).readText())
        assertEquals(listOf(360), offline.about.value[URL]?.qualities)
        val online = fetches(about = PAGE) { it.write("large") }
        assertEquals("large", online.fetched(URL).readText())
        assertEquals(PAGE, online.about.value[URL])
        val before = read.get()
        val _ = fetches(about = PAGE) { error("it is there") }.fetched(URL)
        assertEquals(before, read.get(), "and not again while that stays")
    }

    private fun VideoFetches.fetched(url: String): Path {
        fetch(url)
        return assertIs<VideoFetch.Ready>(settled(url)).file
    }

    private fun Path.aged(hours: Long): Path = Files.setLastModifiedTime(this, FileTime.fromMillis(System.currentTimeMillis() - hours * 3_600_000))

    /** What the files of [url] are called, one of a single quality. */
    private fun nameOf(url: String): String = MessageDigest.getInstance("SHA-256").digest(url.toByteArray()).joinToString("") { "%02x".format(it) }

    private companion object {
        const val COMING = "https://example.com/coming.mp4"
        val PAGE = VideoAbout("Name", "Somebody", "https://example.com/a.jpg", listOf(2160, 1080, 720, 360))
        const val URL = "https://example.com/a.mp4"
    }
}

package dev.hivens.video.fetch

import dev.hivens.module.api.TakenContribution
import dev.hivens.video.fetch.api.VideoFetch
import dev.hivens.video.fetch.api.VideoFetcher
import dev.hivens.video.fetch.api.VideoTarget
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.slf4j.LoggerFactory
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.FileTime
import java.security.MessageDigest

/**
 * The videos in [folder] and the ones on their way there, each fetched once however many ask, in [scope] and not in that of
 * whoever asked. Over [maxBytes] the ones longest unwatched are deleted.
 */
internal class VideoFetches(
    private val folder: Path,
    private val scope: CoroutineScope,
    private val maxBytes: Long = MAX_BYTES,
    private val fetcherOf: (String) -> TakenContribution<VideoFetcher>?,
) {
    private val states = MutableStateFlow<Map<String, VideoFetch>>(emptyMap())
    val all: StateFlow<Map<String, VideoFetch>> = states.asStateFlow()

    private val running = HashMap<String, Job>()

    @Synchronized
    fun fetch(url: String) {
        val before = running[url]
        if (before?.isActive == true) return
        // Said again it would be taken from whoever is watching it.
        if ((states.value[url] as? VideoFetch.Ready)?.let { sizeOf(it.file) > 0L } == true) return
        say(url, VideoFetch.Waiting)
        // One that was stopped may still be on its way out, with its hands on the same file.
        val job = scope.launch(Dispatchers.IO, CoroutineStart.LAZY) {
            before?.join()
            run(url)
        }
        running[url] = job
        job.invokeOnCompletion { forget(url, job) }
        job.start()
    }

    @Synchronized
    fun stop(url: String) {
        val job = running[url]?.takeIf { it.isActive } ?: return
        say(url, VideoFetch.Stopped)
        job.cancel()
    }

    @Synchronized
    private fun forget(url: String, job: Job) {
        if (running[url] === job) running.remove(url)
    }

    private suspend fun run(url: String) {
        val job = kotlinx.coroutines.currentCoroutineContext()[Job]
        // A fetch that was stopped says nothing more, and one begun after it may be speaking already.
        val report = { state: VideoFetch -> synchronized(this) { if (running[url] === job && job?.isActive == true) say(url, state) } }
        try {
            val target = VideoTarget(folder, nameOf(url))
            val file = present(target)
            if (file != null) return report(VideoFetch.Ready(file))
            val fetcher = fetcherOf(url) ?: return report(VideoFetch.Elsewhere)
            Files.createDirectories(folder)
            val fetched = fetcher.item.fetch(url, target, fetcher.services, report)
            if (sizeOf(fetched) == 0L) {
                Files.deleteIfExists(fetched)
                throw IOException("nothing came from $url")
            }
            makeRoom(besides = fetched)
            report(VideoFetch.Ready(fetched))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.warn("{} was not fetched", url, e)
            report(VideoFetch.Failed(e))
        }
    }

    private fun say(url: String, state: VideoFetch) = states.update { it + (url to state) }

    /** The video already there, marked as watched now. */
    private fun present(target: VideoTarget): Path? {
        val name = target.finished(files().map { it.fileName.toString() }) ?: return null
        val file = folder.resolve(name).takeIf { sizeOf(it) > 0L } ?: return null
        val _ = runCatching { Files.setLastModifiedTime(file, FileTime.fromMillis(System.currentTimeMillis())) }
        return file
    }

    private fun makeRoom(besides: Path) {
        val videos = files().filterNot { VideoTarget.isLeftover(it.fileName.toString()) }
        var total = videos.sumOf(::sizeOf)
        val oldestFirst = videos.sortedBy { runCatching { Files.getLastModifiedTime(it).toMillis() }.getOrDefault(0L) }
        for (video in oldestFirst) {
            if (total <= maxBytes) return
            if (video == besides) continue
            val size = sizeOf(video)
            if (runCatching { Files.deleteIfExists(video) }.getOrDefault(false)) total -= size
        }
    }

    private fun files(): List<Path> =
        if (Files.isDirectory(folder)) Files.list(folder).use { all -> all.iterator().asSequence().filter { Files.isRegularFile(it) }.toList() } else emptyList()

    private fun sizeOf(file: Path): Long = runCatching { Files.size(file) }.getOrDefault(0L)

    private companion object {
        val log = LoggerFactory.getLogger(VideoFetches::class.java)
        const val MAX_BYTES = 600L * 1024 * 1024

        /** The names a launcher from before the module gave them, so what it fetched is found. */
        fun nameOf(url: String): String =
            MessageDigest.getInstance("SHA-256").digest(url.toByteArray()).joinToString("") { "%02x".format(it) }
    }
}

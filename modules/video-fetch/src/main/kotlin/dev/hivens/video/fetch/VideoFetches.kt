package dev.hivens.video.fetch

import dev.hivens.module.api.TakenContribution
import dev.hivens.video.fetch.api.VideoAbout
import dev.hivens.video.fetch.api.VideoFetch
import dev.hivens.video.fetch.api.VideoFetcher
import dev.hivens.video.fetch.api.VideoQuality
import dev.hivens.video.fetch.api.VideoTarget
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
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
import kotlin.io.path.readText
import kotlin.io.path.writeText

/** Which quality a video comes in where there are several, as the person last said it. */
internal interface WantedQuality {
    var lines: Int
}

/**
 * The videos in [folder] and the ones on their way there, each fetched once however many ask, in [scope] and not in that of
 * whoever asked. Over [maxBytes] the ones longest unwatched are deleted.
 */
internal class VideoFetches(
    private val folder: Path,
    private val scope: CoroutineScope,
    private val maxBytes: Long = MAX_BYTES,
    private val wanted: WantedQuality,
    private val fetcherOf: (String) -> TakenContribution<VideoFetcher>?,
) {
    private val states = MutableStateFlow<Map<String, VideoFetch>>(emptyMap())
    val all: StateFlow<Map<String, VideoFetch>> = states.asStateFlow()

    private val known = MutableStateFlow<Map<String, VideoAbout>>(emptyMap())
    val about: StateFlow<Map<String, VideoAbout>> = known.asStateFlow()

    private val running = HashMap<String, Job>()

    @Synchronized
    fun fetch(url: String) {
        if (running[url]?.isActive == true) return
        // Said again it would be taken from whoever is watching it.
        if ((states.value[url] as? VideoFetch.Ready)?.let { sizeOf(it.file) > 0L } == true) return
        start(url, standing = null)
    }

    /** The next ones come in this quality too, as the person who chose it would have them. */
    @Synchronized
    fun choose(choice: VideoQuality) {
        wanted.lines = choice.quality
        val standing = (states.value[choice.url] as? VideoFetch.Ready)?.copy(next = null)
        if (standing != null && standing.quality == choice.quality) {
            running[choice.url]?.cancel()
            return say(choice.url, standing)
        }
        start(choice.url, standing)
    }

    @Synchronized
    fun stop(url: String) {
        val job = running[url]?.takeIf { it.isActive } ?: return
        say(url, (states.value[url] as? VideoFetch.Ready)?.copy(next = null) ?: VideoFetch.Stopped)
        job.cancel()
    }

    /** Under the lock. [standing] is what is there of it, which stays until there is another and where there will be none. */
    private fun start(url: String, standing: VideoFetch.Ready?) {
        val before = running[url]
        before?.cancel()
        say(url, over(standing, VideoFetch.Waiting))
        // One that was stopped may still be on its way out, with its hands on the same file.
        val job = scope.launch(Dispatchers.IO, CoroutineStart.LAZY) {
            before?.join()
            run(url, standing)
        }
        running[url] = job
        job.invokeOnCompletion { forget(url, job) }
        job.start()
    }

    private fun over(standing: VideoFetch.Ready?, state: VideoFetch): VideoFetch = when {
        standing == null || state is VideoFetch.Ready -> state
        state is VideoFetch.Running -> standing.copy(next = state)
        else -> standing
    }

    @Synchronized
    private fun forget(url: String, job: Job) {
        if (running[url] === job) running.remove(url)
    }

    private suspend fun run(url: String, standing: VideoFetch.Ready?) {
        val job = currentCoroutineContext()[Job]
        // A fetch that was stopped says nothing more, and one begun after it may be speaking already.
        val report = { state: VideoFetch -> synchronized(this) { if (running[url] === job && job?.isActive == true) say(url, over(standing, state)) } }
        try {
            val fetcher = fetcherOf(url) ?: return report(VideoFetch.Elsewhere)
            Files.createDirectories(folder)
            val about = kept(url) ?: fetcher.item.about(url, fetcher.services, report).also { keep(url, it) }
            known.update { it + (url to about) }
            val quality = about.qualities.nearestTo(wanted.lines)
            val target = VideoTarget(folder, nameOf(url, quality))
            present(target)?.let { return report(VideoFetch.Ready(it, quality)) }
            val fetched = fetcher.item.fetch(url, quality, target, fetcher.services, report)
            if (sizeOf(fetched) == 0L) {
                Files.deleteIfExists(fetched)
                throw IOException("nothing came from $url")
            }
            makeRoom(besides = fetched)
            report(VideoFetch.Ready(fetched, quality))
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
            if (total <= maxBytes) break
            if (video == besides) continue
            val size = sizeOf(video)
            if (runCatching { Files.deleteIfExists(video) }.getOrDefault(false)) total -= size
        }
        // What is said of a video goes with the last of its files.
        val left = files().filterNot { VideoTarget.isLeftover(it.fileName.toString()) }.map(::addressIn).toSet()
        for (about in files()) {
            if (about.fileName.toString().endsWith(ABOUT) && addressIn(about) !in left) runCatching { Files.deleteIfExists(about) }.onFailure { log.debug("{} was not deleted", about, it) }
        }
    }

    /** Beside the videos, so the ones that are there are found, and called what they are, without asking their page again. */
    private fun aboutFile(url: String): Path = folder.resolve(nameOf(url, null) + ABOUT)

    private fun keep(url: String, about: VideoAbout) {
        if (about == VideoAbout()) return
        val _ = runCatching { aboutFile(url).writeText(about.written()) }.onFailure { log.debug("What {} is was not kept", url, it) }
    }

    private fun kept(url: String): VideoAbout? = aboutFile(url).takeIf(Files::isRegularFile)?.let { file ->
        runCatching { aboutFrom(file.readText()) }.onFailure { log.debug("{} says nothing", file, it) }.getOrNull()
    }

    private fun files(): List<Path> =
        if (Files.isDirectory(folder)) Files.list(folder).use { all -> all.iterator().asSequence().filter { Files.isRegularFile(it) }.toList() } else emptyList()

    private fun sizeOf(file: Path): Long = runCatching { Files.size(file) }.getOrDefault(0L)

    private companion object {
        val log = LoggerFactory.getLogger(VideoFetches::class.java)
        const val MAX_BYTES = 600L * 1024 * 1024
        const val ABOUT = ".about.json"

        /** The names a launcher from before the module gave them, so what it fetched is found, and the quality where there is one. */
        fun nameOf(url: String, quality: Int?): String =
            MessageDigest.getInstance("SHA-256").digest(url.toByteArray()).joinToString("") { "%02x".format(it) } + quality?.let { "-$it" }.orEmpty()

        /** The part of a name of [nameOf] that is the address. */
        fun addressIn(file: Path): String = file.fileName.toString().substringBefore('.').substringBefore('-')
    }
}

/** The best of these that is no better than [lines], else the least of them. Null where there are none. */
internal fun List<Int>.nearestTo(lines: Int): Int? = filter { it <= lines }.maxOrNull() ?: minOrNull()

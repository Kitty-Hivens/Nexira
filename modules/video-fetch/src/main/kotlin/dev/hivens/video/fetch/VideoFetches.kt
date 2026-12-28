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
 * whoever asked.
 *
 * All files of [folder] share [maxBytes], a finished video and what a fetch left behind alike. Over it the oldest go, by when
 * they were last watched or written, but never one that somebody holds or that belongs to a fetch under way.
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

    /** How many places show the video of an address now. */
    private val held = HashMap<String, Int>()

    @Synchronized
    fun fetch(url: String) {
        // One that failed or brought its video is still on its way out for a moment, and is no answer to being asked again.
        if (running[url]?.isActive == true && states.value[url] !is VideoFetch.Failed && !isThere(url)) return
        // Said again it would be taken from whoever is watching it.
        val there = fileOf(url)?.takeIf { sizeOf(it) > 0L }
        if (there != null) return watchedNow(there)
        start(url, standing = null)
    }

    @Synchronized
    fun hold(url: String) {
        held[url] = (held[url] ?: 0) + 1
    }

    /** Watched until now, and from now on one of those that may go. */
    @Synchronized
    fun release(url: String) {
        val places = (held[url] ?: return) - 1
        if (places > 0) {
            held[url] = places
            return
        }
        held.remove(url)
        fileOf(url)?.let(::watchedNow)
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
        var fetched: Path? = null
        // A fetch that was stopped says nothing more, and one begun after it may be speaking already.
        val report = { state: VideoFetch -> synchronized(this) { if (running[url] === job && job?.isActive == true) say(url, over(standing, state)) } }
        try {
            val fetcher = fetcherOf(url) ?: return report(VideoFetch.Elsewhere)
            Files.createDirectories(folder)
            val about = aboutOf(url, fetcher, report)
            known.update { it + (url to about) }
            val quality = about.qualities.nearestTo(wanted.lines)
            val target = VideoTarget(folder, nameOf(url, quality))
            present(target)?.let { return report(VideoFetch.Ready(it, quality)) }
            val file = fetcher.item.fetch(url, quality, target, fetcher.services, report)
            if (sizeOf(file) == 0L) {
                Files.deleteIfExists(file)
                throw IOException("nothing came from $url")
            }
            fetched = file
            makeRoom(job, file)
            report(VideoFetch.Ready(file, quality))
        } catch (e: CancellationException) {
            if (fetched == null) makeRoom(job, null)
            throw e
        } catch (e: Exception) {
            log.warn("{} was not fetched", url, e)
            if (fetched == null) makeRoom(job, null)
            report(VideoFetch.Failed(e))
        }
    }

    /** What was kept of [url], unless it depended on something that is another now and its page can be asked again. */
    private suspend fun aboutOf(url: String, fetcher: TakenContribution<VideoFetcher>, report: (VideoFetch) -> Unit): VideoAbout {
        val kept = kept(url)
        val dependsOn = fetcher.item.dependsOn(fetcher.services)
        if (kept != null && kept.dependedOn == dependsOn) return kept.about
        return try {
            fetcher.item.about(url, fetcher.services, report).also { keep(url, Told(it, dependsOn)) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.debug("The page of {} was not read again", url, e)
            kept?.about ?: throw e
        }
    }

    private fun say(url: String, state: VideoFetch) = states.update { it + (url to state) }

    /** Whether the video of [url] is there with no other on its way. Its fetch may still be ending. */
    private fun isThere(url: String): Boolean = (states.value[url] as? VideoFetch.Ready)?.let { it.next == null } == true

    private fun fileOf(url: String): Path? = (states.value[url] as? VideoFetch.Ready)?.file

    /** What is oldest goes first, and this is how old a video is. */
    private fun watchedNow(file: Path) {
        val _ = runCatching { Files.setLastModifiedTime(file, FileTime.fromMillis(System.currentTimeMillis())) }
    }

    /** The video already there, marked as watched now. */
    private fun present(target: VideoTarget): Path? {
        val name = target.finished(files().map { it.fileName.toString() }) ?: return null
        return folder.resolve(name).takeIf { sizeOf(it) > 0L }?.also(::watchedNow)
    }

    /**
     * Holds the folder to its limit as [ended] ends, with the video it [fetched] or null where it was stopped or failed: what
     * that one left is what it goes on from.
     */
    @Synchronized
    private fun makeRoom(ended: Job?, fetched: Path?) {
        val underWay = running.filter { (url, job) -> if (job === ended) fetched == null else !isThere(url) }.keys.mapTo(HashSet()) { nameOf(it, null) }
        val shown = held.keys.mapNotNullTo(HashSet(), ::fileOf)
        val (abouts, videos) = files().partition { it.fileName.toString().endsWith(ABOUT) }
        val left = videos.toMutableList()
        var total = videos.sumOf(::sizeOf)
        for (video in videos.sortedBy { runCatching { Files.getLastModifiedTime(it).toMillis() }.getOrDefault(0L) }) {
            if (total <= maxBytes) break
            if (video == fetched || video in shown || addressIn(video) in underWay) continue
            val size = sizeOf(video)
            if (runCatching { Files.deleteIfExists(video) }.getOrDefault(false)) {
                total -= size
                val _ = left.remove(video)
            }
        }
        // What is said of a video goes with the last of its files, and is there before the first of them.
        val addresses = left.mapTo(HashSet(underWay), ::addressIn)
        for (about in abouts) {
            if (addressIn(about) !in addresses) runCatching { Files.deleteIfExists(about) }.onFailure { log.debug("{} was not deleted", about, it) }
        }
    }

    /** Beside the videos, so the ones that are there are found, and called what they are, without asking their page again. */
    private fun aboutFile(url: String): Path = folder.resolve(nameOf(url, null) + ABOUT)

    private fun keep(url: String, told: Told) {
        if (told.about == VideoAbout()) return
        val _ = runCatching { aboutFile(url).writeText(told.written()) }.onFailure { log.debug("What {} is was not kept", url, it) }
    }

    private fun kept(url: String): Told? = aboutFile(url).takeIf(Files::isRegularFile)?.let { file ->
        runCatching { toldFrom(file.readText()) }.onFailure { log.debug("{} says nothing", file, it) }.getOrNull()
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

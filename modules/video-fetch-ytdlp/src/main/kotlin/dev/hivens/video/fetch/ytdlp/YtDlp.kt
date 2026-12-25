package dev.hivens.video.fetch.ytdlp

import dev.hivens.machine.Arch
import dev.hivens.machine.OS
import dev.hivens.machine.Platform
import dev.hivens.transfer.SkipIfPresent
import dev.hivens.transfer.Transfer
import dev.hivens.transfer.TransferEngine
import dev.hivens.video.fetch.api.VideoAbout
import dev.hivens.video.fetch.api.VideoFetch
import dev.hivens.video.fetch.api.VideoTarget
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.slf4j.LoggerFactory
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.PosixFilePermission
import java.util.concurrent.TimeUnit

/**
 * yt-dlp: the one on the PATH, or the build of its releases for this machine, fetched into [tools] once.
 *
 * A page is read once for both questions: what is on it, and which of its files to fetch.
 */
internal class YtDlp(private val tools: Path, private val transfers: TransferEngine) {
    private val installing = Mutex()

    @Volatile
    private var command: String? = null

    private val pages = Pages()

    /** Joining a picture and a sound takes ffmpeg, and without it there is what comes whole. */
    private val joins: Boolean by lazy { answers("ffmpeg", "-version") }

    /** The qualities of a page are the ones that can be made of it here. */
    suspend fun dependsOn(): String? = withContext(Dispatchers.IO) { if (joins) "ffmpeg" else null }

    suspend fun about(url: String, report: (VideoFetch.Running) -> Unit): VideoAbout = withContext(Dispatchers.IO) {
        page(url, report).let { VideoAbout(it.title, it.by, it.pictureUrl, it.qualities(joins)) }
    }

    suspend fun fetch(url: String, quality: Int?, target: VideoTarget, report: (VideoFetch.Running) -> Unit): Path = withContext(Dispatchers.IO) {
        val page = page(url, report)
        val choice = page.choose(quality, joins)
        val info = target.folder.resolve("${target.name}.info.json")
        try {
            Files.writeString(info, page.json)
            val counted = Counted(choice.sumOf { it.bytes ?: 0L })
            run(downloadArgs(program(report), target.folder.resolve("${target.name}.%(ext)s").toString(), info.toString(), choice.map { it.id })) { line ->
                progressIn(line)?.let { report(counted.of(it)) }
            }
        } catch (e: IOException) {
            // It may be what the page said that is no longer so.
            pages.forget(url)
            throw e
        } finally {
            Files.deleteIfExists(info)
        }
        val names = Files.list(target.folder).use { files -> files.iterator().asSequence().map { it.fileName.toString() }.toList() }
        target.folder.resolve(target.finished(names) ?: throw IOException("yt-dlp left no video for $url"))
    }

    private suspend fun page(url: String, report: (VideoFetch.Running) -> Unit): Page {
        pages.of(url)?.let { return it }
        val program = program(report)
        report(VideoFetch.ReadingPage)
        var json: String? = null
        run(pageArgs(program, url)) { line -> if (line.startsWith("{")) json = line }
        return Page.of(json ?: throw IOException("yt-dlp said nothing of $url")).also { pages.keep(url, it) }
    }

    private suspend fun program(report: (VideoFetch.Running) -> Unit): String =
        command ?: installing.withLock { command ?: found(report).also { command = it } }

    private suspend fun found(report: (VideoFetch.Running) -> Unit): String {
        if (answers("yt-dlp")) return "yt-dlp"
        val asset = releaseAsset(OS.platform, OS.arch) ?: throw IOException("yt-dlp has no build for ${OS.platform}/${OS.arch}")
        val own = tools.resolve(asset)
        if (Files.isRegularFile(own) && answers(own.toString())) return own.toString()
        report(VideoFetch.InstallingTool())
        transfers.fetch(Transfer(url = "$RELEASES/$asset", dest = own, skip = SkipIfPresent.Never)) { done, total ->
            report(VideoFetch.InstallingTool(done, total))
        }
        if (!OS.isWindows) makeExecutable(own)
        // Its releases name no hash this reads, so a build that does not answer is what tells a broken download.
        if (!answers(own.toString())) throw IOException("the yt-dlp that was fetched does not run")
        log.info("yt-dlp is at {}", own)
        return own.toString()
    }

    private fun makeExecutable(file: Path) {
        try {
            Files.setPosixFilePermissions(
                file,
                Files.getPosixFilePermissions(file) + setOf(PosixFilePermission.OWNER_EXECUTE, PosixFilePermission.GROUP_EXECUTE, PosixFilePermission.OTHERS_EXECUTE),
            )
        } catch (e: IOException) {
            log.warn("{} was not made executable", file, e)
        }
    }

    private fun answers(program: String, question: String = "--version"): Boolean = runCatching {
        val process = ProcessBuilder(program, question).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start()
        if (!process.waitFor(ANSWER_SECONDS, TimeUnit.SECONDS)) {
            process.destroyForcibly()
            return false
        }
        process.exitValue() == 0
    }.getOrDefault(false)

    /** Runs [command] to its end and hands over every line it prints. Cancelled, it takes the program down with it. */
    private suspend fun run(command: List<String>, line: (String) -> Unit) {
        val process = ProcessBuilder(command).redirectErrorStream(true).start()
        val said = ArrayDeque<String>()
        // On a thread of its own, since a pipe nobody empties stops the program.
        val reader = Thread.ofVirtual().start {
            val _ = runCatching {
                process.inputStream.bufferedReader().forEachLine {
                    line(it)
                    synchronized(said) {
                        said += it.take(LINE_KEPT)
                        if (said.size > LINES_KEPT) said.removeFirst()
                    }
                }
            }
        }
        val until = System.nanoTime() + TimeUnit.SECONDS.toNanos(DOWNLOAD_SECONDS)
        try {
            // In short waits, since a blocked one cannot be cancelled.
            while (!process.waitFor(WAIT_MILLIS, TimeUnit.MILLISECONDS)) {
                currentCoroutineContext().ensureActive()
                if (System.nanoTime() >= until) throw IOException("yt-dlp took longer than $DOWNLOAD_SECONDS s")
            }
        } catch (e: CancellationException) {
            kill(process)
            throw e
        } catch (e: IOException) {
            kill(process)
            throw e
        }
        reader.join(READER_MILLIS)
        if (process.exitValue() != 0) throw IOException("yt-dlp ended with ${process.exitValue()}: ${synchronized(said) { said.joinToString("\n") }}")
    }

    /**
     * A release build unpacks itself and runs the program as a child, which outlives it. The children are listed first,
     * since an orphan is no longer among them.
     */
    private fun kill(process: Process) {
        val children = runCatching { process.descendants().toList() }.getOrDefault(emptyList())
        process.destroyForcibly()
        children.forEach { it.destroyForcibly() }
        val _ = runCatching { process.waitFor(ANSWER_SECONDS, TimeUnit.SECONDS) }
    }

    /** Several files on their way one after another as one of [total] bytes: yt-dlp counts each from nothing. */
    internal class Counted(private val total: Long) {
        private var before = 0L
        private var last = 0L

        fun of(step: VideoFetch.Downloading): VideoFetch.Downloading {
            if (step.doneBytes < last) before += last
            last = step.doneBytes
            return VideoFetch.Downloading(before + last, maxOf(total, before + step.totalBytes))
        }
    }

    internal companion object {
        private val log = LoggerFactory.getLogger(YtDlp::class.java)
        private const val RELEASES = "https://github.com/yt-dlp/yt-dlp/releases/latest/download"

        /** For a page that names no file apart: picture and sound in one, whichever it is. */
        private const val WHOLE = "best[vcodec!=none][acodec!=none]"
        private const val DOWNLOAD_SECONDS = 1_800L
        private const val ANSWER_SECONDS = 5L
        private const val WAIT_MILLIS = 200L
        private const val READER_MILLIS = 2_000L
        private const val LINES_KEPT = 20
        private const val LINE_KEPT = 300
        internal const val PROGRESS = "nx-progress"

        internal fun pageArgs(program: String, url: String): List<String> = listOf(program, "--dump-single-json", "--no-playlist", url)

        /**
         * Fetches the files [ids] of the page kept in [info], and joins them where there are two. Never with `--no-part`: it
         * writes under the finished name, and a fetch that was stopped would leave a cut video there for good.
         *
         * The person's own configuration is read as well, for its cookies and its proxy, and these come after it. What it may
         * ask for beside the video or in its place is taken back here.
         */
        internal fun downloadArgs(program: String, output: String, info: String, ids: List<String>): List<String> = listOf(
            program,
            "--load-info-json", info,
            "-f", if (ids.isEmpty()) WHOLE else ids.joinToString("+"),
            // A line for each step. By default it writes one line over itself.
            "--newline",
            "--progress-template", "download:$PROGRESS %(progress.downloaded_bytes)s %(progress.total_bytes)s %(progress.total_bytes_estimate)s",
            "--no-write-thumbnail",
            // Nothing takes `--extract-audio` back, so what is left of it is a rule for mp3 files alone, which no video is.
            "--audio-format", "mp3>mp3",
            "-o", output,
        )

        /** The step a line of its progress tells, or null for any other. It prints `NA` for what it does not know, and an estimate with a fraction. */
        internal fun progressIn(line: String): VideoFetch.Downloading? {
            if (PROGRESS !in line) return null
            val counts = line.substringAfter(PROGRESS).trim().split(' ').map { it.toDoubleOrNull()?.toLong() }
            val done = counts.getOrNull(0) ?: return null
            return VideoFetch.Downloading(done, (counts.getOrNull(1) ?: counts.getOrNull(2) ?: 0L).coerceAtLeast(0L))
        }

        internal fun releaseAsset(platform: Platform, arch: Arch): String? = when (platform) {
            Platform.WINDOWS -> "yt-dlp.exe"
            Platform.MACOS -> "yt-dlp_macos"
            Platform.LINUX -> if (arch == Arch.ARM64) "yt-dlp_linux_aarch64" else "yt-dlp_linux"
            Platform.UNKNOWN -> null
        }
    }
}

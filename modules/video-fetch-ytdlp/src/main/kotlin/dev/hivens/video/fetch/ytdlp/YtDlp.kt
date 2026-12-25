package dev.hivens.video.fetch.ytdlp

import dev.hivens.machine.Arch
import dev.hivens.machine.OS
import dev.hivens.machine.Platform
import dev.hivens.transfer.SkipIfPresent
import dev.hivens.transfer.Transfer
import dev.hivens.transfer.TransferEngine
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

/** yt-dlp: the one on the PATH, or the build of its releases for this machine, fetched into [tools] once. */
internal class YtDlp(private val tools: Path, private val transfers: TransferEngine) {
    private val installing = Mutex()

    @Volatile
    private var command: String? = null

    suspend fun fetch(url: String, target: VideoTarget, report: (VideoFetch.Running) -> Unit): Path = withContext(Dispatchers.IO) {
        val program = command ?: installing.withLock { command ?: found(report).also { command = it } }
        report(VideoFetch.ReadingPage)
        run(downloadArgs(program, target.folder.resolve("${target.name}.%(ext)s").toString(), url)) { line -> progressIn(line)?.let(report) }
        val names = Files.list(target.folder).use { files -> files.iterator().asSequence().map { it.fileName.toString() }.toList() }
        target.folder.resolve(target.finished(names) ?: throw IOException("yt-dlp left no video for $url"))
    }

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

    private fun answers(program: String): Boolean = runCatching {
        val process = ProcessBuilder(program, "--version").redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start()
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
                        said += it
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

    internal companion object {
        private val log = LoggerFactory.getLogger(YtDlp::class.java)
        private const val RELEASES = "https://github.com/yt-dlp/yt-dlp/releases/latest/download"

        /** Picture and sound in one file, since joining two takes ffmpeg. No taller than 720, as the whole file is fetched. */
        private const val FORMAT = "best[height<=720][vcodec!=none][acodec!=none]/best[vcodec!=none][acodec!=none]"
        private const val DOWNLOAD_SECONDS = 600L
        private const val ANSWER_SECONDS = 5L
        private const val WAIT_MILLIS = 200L
        private const val READER_MILLIS = 2_000L
        private const val LINES_KEPT = 20
        internal const val PROGRESS = "nx-progress"

        /**
         * Never with `--no-part`: it writes under the finished name, and a fetch that was stopped would leave a cut video
         * there for good.
         */
        internal fun downloadArgs(program: String, output: String, url: String): List<String> = listOf(
            program,
            "-f", FORMAT,
            "--no-playlist",
            // A line for each step. By default it writes one line over itself.
            "--newline",
            "--progress-template", "download:$PROGRESS %(progress.downloaded_bytes)s %(progress.total_bytes)s %(progress.total_bytes_estimate)s",
            "-o", output,
            url,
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

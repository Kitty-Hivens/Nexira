package dev.hivens.diagnostics

import dev.hivens.actions.ActionRing
import dev.hivens.app.information.api.AppInformation
import dev.hivens.files.readUtf8
import dev.hivens.machine.HostSystem
import org.slf4j.LoggerFactory
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.TimeZone
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Everything whoever reads a report needs, in one ZIP under the data folder:
 *
 * ```
 * nexira-diagnostic-<sessionId>-<timestamp>.zip
 *   system-info.txt    the system, the runtime, memory, the folders
 *   action-ring.txt    the last actions
 *   logs/              launcher.log, network.log, game.log, crash.log
 *   crash-reports/     every crash report there is
 * ```
 *
 * Every entry goes through [Scrub]. The logs are redacted as they are written too, and a line that got past that still
 * leaves the machine clean.
 */
internal object BundleArchive {

    private val log = LoggerFactory.getLogger(BundleArchive::class.java)
    private val fileTime = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss").withZone(ZoneId.systemDefault())
    private val logFiles = listOf("launcher.log", "network.log", "game.log", "crash.log")
    private val session: String get() = System.getProperty("nexira.sessionId") ?: "unknown"

    /** Makes the bundle of the launcher that keeps its files in [data]. [switchedOff] and [renderer] go into it as they are. */
    fun make(data: Path, switchedOff: Set<String> = emptySet(), renderer: String = "unknown"): Path {
        val bundle = Files.createDirectories(data).resolve("nexira-diagnostic-$session-${fileTime.format(Instant.now())}.zip")
        ZipOutputStream(Files.newOutputStream(bundle)).use { zip ->
            zip.entry("system-info.txt", systemInfo(data, switchedOff, renderer))
            zip.entry("action-ring.txt", lastActions())
            logFiles.forEach { name ->
                val file = logsIn(data).resolve(name)
                if (Files.exists(file)) zip.entry("logs/$name", textOf(file))
            }
            val crashes = crashesIn(data)
            if (Files.exists(crashes)) {
                Files.list(crashes).use { files ->
                    // A link among the reports would bring whatever it points at into a bundle about to be sent away.
                    files.filter { Files.isRegularFile(it, LinkOption.NOFOLLOW_LINKS) }.forEach { zip.entry("crash-reports/${it.fileName}", textOf(it)) }
                }
            }
        }
        log.info("Diagnostic bundle written: {}", bundle.toAbsolutePath())
        return bundle
    }

    private fun ZipOutputStream.entry(name: String, content: String) {
        putNextEntry(ZipEntry(name))
        write(Scrub.clean(content).toByteArray(Charsets.UTF_8))
        closeEntry()
    }

    /** One file that cannot be read is named in its place: a bundle without one log is far better than none. */
    private fun textOf(file: Path): String = runCatching { readUtf8(file) }.getOrElse { e ->
        log.warn("Diagnostic bundle: {} could not be read", file, e)
        "<unreadable: ${e.javaClass.simpleName}: ${e.message}>"
    }

    private fun systemInfo(data: Path, switchedOff: Set<String>, renderer: String): String = buildString {
        val runtime = Runtime.getRuntime()
        appendLine("==============================")
        appendLine(" Nexira diagnostic bundle")
        appendLine("==============================")
        appendLine(" Generated  : ${DateTimeFormatter.ISO_INSTANT.format(Instant.now())}")
        appendLine(" Version    : ${AppInformation.found.version}")
        appendLine(" SessionId  : $session")
        // What recovery switched off stays off across restarts and changes what whole features do, and nothing else in
        // the bundle says so.
        appendLine(" Modules off: ${switchedOff.sorted().joinToString(", ").ifEmpty { "(none)" }}")
        appendLine()
        appendLine(" OS         : ${HostSystem.info.os}")
        appendLine(" JVM        : ${HostSystem.info.javaVersion} (${HostSystem.info.javaVendor})")
        appendLine(" JVM home   : ${System.getProperty("java.home").orEmpty()}")
        // What the window is drawn by, not what was asked for: drawing in software is felt across the whole machine and
        // is reported as the system being slow.
        appendLine(" Renderer   : $renderer")
        appendLine(" Locale     : ${Locale.getDefault()}")
        appendLine(" Timezone   : ${TimeZone.getDefault().id}")
        appendLine()
        appendLine(" CPU cores  : ${runtime.availableProcessors()}")
        appendLine(" Max heap   : ${runtime.maxMemory() / 1_000_000} MB")
        appendLine(" Total heap : ${runtime.totalMemory() / 1_000_000} MB")
        appendLine(" Free heap  : ${runtime.freeMemory() / 1_000_000} MB")
        appendLine()
        appendLine(" user.home  : ${System.getProperty("user.home").orEmpty()}")
        appendLine(" user.dir   : ${System.getProperty("user.dir").orEmpty()}")
        appendLine(" data.dir   : ${data.toAbsolutePath()}")
        appendLine(" logs.dir   : ${logsIn(data).toAbsolutePath()}")
    }

    private fun lastActions(): String = buildString {
        val entries = ActionRing.snapshot()
        appendLine("Action ring (oldest first, last ${ActionRing.CAPACITY} entries):")
        if (entries.isEmpty()) appendLine("  (no actions recorded yet)")
        entries.forEach { appendLine("  [${ENTRY_TIME.format(it.timestamp)}] ${it.text}") }
    }
}

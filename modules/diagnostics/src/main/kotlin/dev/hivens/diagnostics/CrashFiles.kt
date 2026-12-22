package dev.hivens.diagnostics

import dev.hivens.actions.ActionRing
import dev.hivens.app.files.api.AppFiles
import dev.hivens.app.information.api.AppInformation
import dev.hivens.diagnostics.api.CrashReport
import dev.hivens.diagnostics.api.CrashReports
import dev.hivens.files.AtomicFiles
import dev.hivens.machine.HostSystem
import java.nio.file.Files
import java.nio.file.Path
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** What is known at a crash, kept as it was then: a process may go on after one, and the last actions with it. */
internal class Crash(
    val at: Instant,
    val version: String,
    val os: String,
    val java: String,
    val maxMemoryMb: Long,
    /** Oldest first. */
    val actions: List<ActionRing.Entry>,
    val thread: String,
    val stackTrace: String,
) {
    companion object {
        fun of(thrown: Throwable, thread: Thread): Crash = Crash(
            at = Instant.now(),
            version = AppInformation.found.version,
            os = "${HostSystem.info.osName} ${HostSystem.info.osVersion} (${HostSystem.info.osArch})",
            java = "${HostSystem.info.javaVersion} (${HostSystem.info.javaVendor})",
            maxMemoryMb = Runtime.getRuntime().maxMemory() / 1_000_000,
            actions = ActionRing.snapshot(),
            thread = thread.name,
            stackTrace = thrown.stackTraceToString(),
        )
    }
}

/**
 * Crash reports as text files under [data]'s `crash-reports`. The folder is asked for at each crash, since a move of the
 * data folder finished at start changes it.
 */
class CrashFiles internal constructor(private val data: () -> Path) : CrashReports {

    /** The one the class path finds. */
    constructor() : this({ AppFiles.found.folder })

    override fun write(thrown: Throwable, thread: Thread): CrashReport {
        val crash = Crash.of(thrown, thread)
        val folder = Files.createDirectories(crashesIn(data()))
        val file = folder.resolve("crash-${FILE_TIME.format(crash.at)}.txt")
        // The notice of a crash offers this file to be sent away, and an exception's message echoes what the failing
        // call was given, a token in an address among it.
        AtomicFiles.writeString(file, Scrub.clean(text(crash)))
        return CrashReport(file, IssueUrls.crash(crash))
    }

    private fun text(crash: Crash): String = buildString {
        appendLine("===================================")
        appendLine(" Nexira Crash Report")
        appendLine("===================================")
        appendLine(" Generated : ${crash.at}")
        appendLine(" Version   : ${crash.version}")
        appendLine(" OS        : ${crash.os}")
        appendLine(" Java      : ${crash.java}")
        appendLine(" Max RAM   : ${crash.maxMemoryMb} MB")
        appendLine(" Thread    : ${crash.thread}")
        appendLine()
        appendLine(" Recent actions (oldest first):")
        if (crash.actions.isEmpty()) appendLine("   (none recorded)")
        crash.actions.forEach { appendLine("   [${ENTRY_TIME.format(it.timestamp)}] ${it.text}") }
        appendLine()
        appendLine(" Stack Trace:")
        appendLine(crash.stackTrace)
        appendLine("===================================")
    }

    private companion object {
        val FILE_TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH-mm-ss").withZone(ZoneId.systemDefault())
    }
}

internal val ENTRY_TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss.SSS").withZone(ZoneId.systemDefault())

internal fun logsIn(data: Path): Path = data.resolve("logs")

internal fun crashesIn(data: Path): Path = data.resolve("crash-reports")

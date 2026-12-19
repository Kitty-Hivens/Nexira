package dev.hivens.launcher

import dev.hivens.machine.HostSystem
import dev.hivens.app.information.api.AppInformation
import dev.hivens.redaction.Redactor
import dev.hivens.core.diag.ActionRing
import dev.hivens.launcher.platform.PlatformPaths
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Builds and persists crash reports -- headless diagnostics. The GUI's
 * post-crash Swing dialog lives with the UI layer (it is the one consumer
 * of a report that needs a toolkit).
 *
 * Constructor-injected [paths] (rather than a mutable static field
 * resolved from `PlatformPaths.system()`) so all the other declared
 * components and this one share one `PlatformPaths` instance --
 * a mid-session migration via [dev.hivens.app.files.api.AppFiles.finishMove] would
 * otherwise leave crash reports landing in the old directory while
 * everything else writes to the new one.
 *
 * The entrypoint bootstrap constructs an instance directly because it runs
 * before the services start; the same type is also declared as a service
 * so later components can read it by type.
 */
class CrashReporter(
    private val paths: PlatformPaths,
) {
    data class CrashReport(
        val timestamp: String,
        val version: String,
        val osName: String,
        val osVersion: String,
        val osArch: String,
        val jvmVersion: String,
        val jvmVendor: String,
        val maxMemoryMb: Long,
        /** Snapshot of [ActionRing] at crash time, oldest-first. */
        val actions: List<ActionRing.Entry>,
        val thread: String,
        val stackTrace: String,
    )

    fun generate(throwable: Throwable, thread: Thread): CrashReport {
        val rt = Runtime.getRuntime()
        return CrashReport(
            timestamp = Instant.now().toString(),
            version = AppInformation.found.version,
            osName = HostSystem.info.osName,
            osVersion = HostSystem.info.osVersion,
            osArch = HostSystem.info.osArch,
            jvmVersion = HostSystem.info.javaVersion,
            jvmVendor = HostSystem.info.javaVendor,
            maxMemoryMb = rt.maxMemory() / 1_000_000,
            actions = ActionRing.snapshot(),
            thread = thread.name,
            stackTrace = throwable.stackTraceToString(),
        )
    }

    fun saveToDisk(report: CrashReport): File {
        val crashDir = paths.crashDir.toFile()
        crashDir.mkdirs()

        val ts = FILENAME_FMT.format(Instant.parse(report.timestamp))
        val file = File(crashDir, "crash-$ts.txt")

        // Redacted on the way to disk, not only on the way out of it. The
        // dialog this file feeds tells the user to send it to the developers,
        // and a stack trace echoes what the failing call was given -- exception
        // messages carry URL parameters, and an accessToken rides in one. The
        // bundle and the issue prefill redact too; that is now defence in
        // depth rather than the only pass.
        file.writeText(Redactor.redact(buildString {
            appendLine("===================================")
            appendLine(" Nexira Crash Report")
            appendLine("===================================")
            appendLine(" Generated : ${report.timestamp}")
            appendLine(" Version   : ${report.version}")
            appendLine(" OS        : ${report.osName} ${report.osVersion} (${report.osArch})")
            appendLine(" Java      : ${report.jvmVersion} (${report.jvmVendor})")
            appendLine(" Max RAM   : ${report.maxMemoryMb} MB")
            appendLine(" Thread    : ${report.thread}")
            appendLine()
            appendLine(" Recent actions (oldest first):")
            if (report.actions.isEmpty()) {
                appendLine("   (none recorded)")
            } else {
                report.actions.forEach { entry ->
                    appendLine("   [${ENTRY_TIME_FMT.format(entry.timestamp)}] ${entry.text}")
                }
            }
            appendLine()
            appendLine(" Stack Trace:")
            appendLine(report.stackTrace)
            appendLine("===================================")
        }))

        return file
    }

    companion object {
        private val FILENAME_FMT: DateTimeFormatter =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH-mm-ss").withZone(ZoneId.systemDefault())
        private val ENTRY_TIME_FMT: DateTimeFormatter =
            DateTimeFormatter.ofPattern("HH:mm:ss.SSS").withZone(ZoneId.systemDefault())
    }
}

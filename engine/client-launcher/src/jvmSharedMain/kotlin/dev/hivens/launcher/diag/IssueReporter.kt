package dev.hivens.launcher.diag

import dev.hivens.machine.HostSystem
import dev.hivens.app.information.api.AppInformation
import dev.hivens.redaction.Redactor
import dev.hivens.launcher.CrashReporter
import java.net.URLEncoder
import java.nio.file.Path
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Builds pre-filled GitHub `/issues/new?title=&body=&labels=` URLs for the two
 * Beacon entry points: crash dialog and diagnostic bundle dialog. Opening one
 * of these URLs takes the user to a GitHub Issue editor with everything we
 * could autofill already in place -- they review, edit, submit. The report is in
 * the URL, so GitHub receives it as the browser opens the page, before Submit:
 * what the person reviews there has already reached GitHub, and only the issue
 * waits for their word.
 *
 * This is the principled alternative to telemetry: convenience for both
 * sides without a phone-home codepath in the binary. The launcher
 * never POSTs anything; the browser does, with the user reviewing.
 *
 * URL length budget: ~8 KB is the practical cap before browsers (Chrome/Firefox)
 * start truncating GET URLs. We aim for ≤ 6500 chars total so title + body URL-
 * encoded fit comfortably with the the issue URL's own prefix and labels.
 */
object IssueReporter {

    /**
     * URL-encoded body budget. Browsers truncate GET URLs around 8 KB; this
     * leaves headroom for the GitHub path, title, labels. Trimming by
     * URL-encoded length (not raw) matters for Cyrillic / non-ASCII text
     * which expands ~3x under percent-encoding.
     */
    private const val MAX_BODY_URL_ENCODED = 6500
    private const val ACTION_RING_LIMIT = 20
    private const val STACK_TRACE_LIMIT = 3000

    private val entryTimeFmt = DateTimeFormatter.ofPattern("HH:mm:ss.SSS")
        .withZone(ZoneId.systemDefault())

    /** URL that opens a new Issue pre-filled with the crash report. */
    fun crashIssueUrl(
        report: CrashReporter.CrashReport,
        prompts: ReportPrompts = ReportPrompts.English,
    ): String {
        // Title also goes through Redactor: it ends up in the GET URL, which
        // means browser history / corporate proxy logs / GitHub request logs
        // would all see it raw. Body redaction alone isn't enough. The home
        // directory is folded for the same reason the bundle body names only a
        // file: an exception about a file under it carries the account name.
        val rawTitle = "[crash] ${report.thread}: ${report.stackTrace.lineSequence().firstOrNull().orEmpty().take(120)}"
        val title = DiagnosticBundle.foldHome(Redactor.redact(rawTitle))
        val body = buildCrashBody(report, prompts)
        return buildUrl(title = title, body = body, labels = "crash,auto-report")
    }

    /** URL that opens a new Issue with instructions to attach the bundle ZIP. */
    fun bundleIssueUrl(
        bundlePath: Path,
        prompts: ReportPrompts = ReportPrompts.English,
    ): String {
        val title = "[bug] "
        val body = buildBundleBody(bundlePath, prompts)
        return buildUrl(title = title, body = body, labels = "bug,with-bundle")
    }

    // ── Body templates ──────────────────────────────────────────────────────

    private fun buildCrashBody(report: CrashReporter.CrashReport, prompts: ReportPrompts): String {
        // Use the snapshot frozen at crash time, NOT a fresh ActionRing.snapshot():
        // if the process keeps running after an uncaught exception (which the
        // default handler does -- it shows the dialog without exiting), the ring
        // accumulates more entries before the user clicks "Report on GitHub",
        // and we'd ship a body that doesn't match the crash file the user
        // can also see on disk. report.actions is the authoritative crash-time
        // state.
        val ring = report.actions.takeLast(ACTION_RING_LIMIT)
        val ringBlock = if (ring.isEmpty()) "_(no actions recorded)_"
        else ring.joinToString("\n") { e ->
            "- `[${entryTimeFmt.format(e.timestamp)}]` ${e.text}"
        }
        val truncatedStack = report.stackTrace.take(STACK_TRACE_LIMIT) +
            if (report.stackTrace.length > STACK_TRACE_LIMIT) "\n... (truncated; full trace in crash file)" else ""

        // All free-form fields routed through Redactor -- defense in
        // depth. Stack traces can include URL params with tokens,
        // which is the realistic leak surface the body redaction
        // catches.
        return DiagnosticBundle.foldHome(Redactor.redact(buildString {
            appendLine("## ${prompts.describeHeading}")
            appendLine("<!-- ${prompts.crashHint} ${prompts.languageNudge} -->")
            appendLine()
            appendLine("## Crash report")
            appendLine()
            appendLine("- **Version:** ${report.version}")
            appendLine("- **OS:** ${report.osName} ${report.osVersion} (${report.osArch})")
            appendLine("- **JVM:** ${report.jvmVersion} (${report.jvmVendor})")
            appendLine("- **Max heap:** ${report.maxMemoryMb} MB")
            appendLine("- **Thread:** `${report.thread}`")
            appendLine("- **Generated:** ${report.timestamp}")
            appendLine()
            appendLine("## Recent actions")
            appendLine(ringBlock)
            appendLine()
            appendLine("## Stack trace")
            appendLine("```")
            appendLine(truncatedStack)
            appendLine("```")
            appendLine()
            appendLine("---")
            appendLine("_Auto-generated by Nexira Beacon. Edit before submitting if needed._")
        })).trimToUrlBudget()
    }

    private fun buildBundleBody(bundlePath: Path, prompts: ReportPrompts): String = buildString {
        // ONLY the file name lands in the URL -- never the absolute path. The
        // absolute path leaks `~/.local/share/...` (Linux) or
        // `C:\Users\<username>\AppData\...` (Windows) into the GitHub URL,
        // which becomes part of browser history, proxy logs, GitHub request
        // logs. The user's clipboard already has the full path (set by the
        // caller in SettingsScreen.onClick), so they have what they need to
        // locate the file locally.
        val bundleName = bundlePath.fileName?.toString() ?: "diagnostic-bundle.zip"
        appendLine("## ${prompts.describeHeading}")
        appendLine("<!-- ${prompts.bundleHint} ${prompts.languageNudge} -->")
        appendLine()
        appendLine("## Diagnostic bundle")
        appendLine()
        appendLine(prompts.bundleCreatedFor(bundleName))
        appendLine()
        appendLine(prompts.bundleAttach)
        appendLine("Contents: redacted launcher / network / game / crash logs, action ring, system info, crash reports.")
        appendLine()
        appendLine("---")
        appendLine("- **Nexira version:** ${AppInformation.found.version}")
        appendLine("- **OS:** ${HostSystem.info.os}")
    }.trimToUrlBudget()

    // ── URL assembly ────────────────────────────────────────────────────────

    private fun buildUrl(title: String, body: String, labels: String): String {
        val titleEnc  = URLEncoder.encode(title, "UTF-8")
        val bodyEnc   = URLEncoder.encode(body, "UTF-8")
        val labelsEnc = URLEncoder.encode(labels, "UTF-8")
        return "https://github.com/${AppInformation.found.repository}/issues/new?title=$titleEnc&body=$bodyEnc&labels=$labelsEnc"
    }

    /**
     * Trim until the URL-encoded form fits under [MAX_BODY_URL_ENCODED].
     * Cuts in coarse 200-char steps so the encode-and-measure loop runs at
     * most a few dozen times even on a worst-case ASCII body that was
     * already near the budget.
     */
    private fun String.trimToUrlBudget(): String {
        var result = this
        while (result.isNotEmpty() &&
            URLEncoder.encode(result, "UTF-8").length > MAX_BODY_URL_ENCODED) {
            result = result.dropLast(200)
        }
        return result
    }
}

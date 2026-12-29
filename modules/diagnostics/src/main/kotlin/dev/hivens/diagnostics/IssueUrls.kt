package dev.hivens.diagnostics

import dev.hivens.app.information.api.AppInformation
import dev.hivens.machine.HostSystem
import java.net.URLEncoder
import java.nio.file.Path

/**
 * Addresses of a new GitHub issue with the report filled in. The launcher sends nothing: the browser does, on the
 * person's word. The report is in the address, so GitHub has it as the page opens, before Submit, and the address stays
 * in the browser's history. That is why the title and the body both go through [Scrub] and a bundle is named by its file
 * alone.
 *
 * What whoever picks the issue up reads is English, or one section would be called four things. The lines the person
 * reads while filling it in are in their language for a bundle. A crash has them in English, since it can come before a
 * language is known.
 */
internal object IssueUrls {

    /**
     * Browsers cut an address at around 8 KB, and the rest of it needs room too. Measured encoded, since Cyrillic grows
     * threefold.
     */
    private const val MAX_BODY_ENCODED = 6500
    private const val MAX_ACTIONS = 20
    private const val MAX_STACK_TRACE = 3000

    fun crash(crash: Crash): String {
        val actions = crash.actions.takeLast(MAX_ACTIONS)
        val body = buildString {
            appendLine("## Description")
            appendLine("<!-- What were you doing when the launcher crashed? Please write in English if you can. -->")
            appendLine()
            appendLine("## Crash report")
            appendLine()
            appendLine("- **Version:** ${crash.version}")
            appendLine("- **OS:** ${crash.os}")
            appendLine("- **JVM:** ${crash.java}")
            appendLine("- **Max heap:** ${crash.maxMemoryMb} MB")
            appendLine("- **Thread:** `${crash.thread}`")
            appendLine("- **Generated:** ${crash.at}")
            appendLine()
            appendLine("## Recent actions")
            if (actions.isEmpty()) appendLine("_(no actions recorded)_")
            actions.forEach { appendLine("- `[${ENTRY_TIME.format(it.timestamp)}]` ${it.text}") }
            appendLine()
            appendLine("## Stack trace")
            appendLine("```")
            appendLine(crash.stackTrace.take(MAX_STACK_TRACE))
            if (crash.stackTrace.length > MAX_STACK_TRACE) appendLine("... (truncated, the whole trace is in the crash file)")
            appendLine("```")
        }
        val title = "[crash] ${crash.thread}: ${crash.stackTrace.lineSequence().firstOrNull().orEmpty().take(120)}"
        return url(title, body, labels = "crash,auto-report")
    }

    /** [text] is a line of this module's in the person's language, by its key. */
    fun bundle(bundle: Path, text: (key: String, args: Array<Any>) -> String): String {
        fun line(key: String, vararg args: Any) = text(key, arrayOf(*args))
        val body = buildString {
            appendLine("## ${line("diagnostics.report.describe")}")
            appendLine("<!-- ${line("diagnostics.report.problem")} ${line("diagnostics.report.english")} -->")
            appendLine()
            appendLine("## Diagnostic bundle")
            appendLine()
            appendLine(line("diagnostics.report.made", bundle.fileName.toString()))
            appendLine()
            appendLine(line("diagnostics.report.attach"))
            appendLine("Contents: redacted launcher / network / game / crash logs, action ring, system info, crash reports.")
            appendLine()
            appendLine("---")
            appendLine("- **Nexira version:** ${AppInformation.found.version}")
            appendLine("- **OS:** ${HostSystem.info.os}")
        }
        return url("[bug] ", body, labels = "bug,with-bundle")
    }

    private fun url(title: String, body: String, labels: String): String {
        var fitting = Scrub.clean(body)
        while (encoded(fitting).length > MAX_BODY_ENCODED) fitting = fitting.dropLast(200)
        return "https://github.com/${AppInformation.found.repository}/issues/new" +
            "?title=${encoded(Scrub.clean(title))}&body=${encoded(fitting)}&labels=${encoded(labels)}"
    }

    private fun encoded(text: String): String = URLEncoder.encode(text, "UTF-8")
}

package dev.hivens.console

import dev.hivens.console.api.ConsoleCommand
import dev.hivens.console.api.GameConsole
import dev.hivens.console.api.LogType
import dev.hivens.core.diag.MemoryReport
import dev.hivens.i18n.api.Strings
import org.slf4j.LoggerFactory

/**
 * The commands the console answers with nothing else brought in. What another part of the launcher answers, the
 * developer overlay's toggle or a restart say, it adds itself ([GameConsole.addCommand]).
 *
 * The console matches the whole typed line against the keys, so a multi-word name is a name and needs no argument
 * parser: "mem full" is simply a second entry.
 *
 * A name is typed and stays as it is written. Everything a reader is shown, the summaries and what a command prints,
 * is read from the console's own words, so a console inside a translated interface answers in the same language.
 *
 * The memory commands exist because the numbers that matter are host-dependent. Heap ceiling, collector thread count
 * and region size are all derived from the machine's RAM and cores, so a measurement taken on one computer says little
 * about anyone else's, and the person who can answer "is this build heavy on your hardware" is the person running it.
 */
internal object BuiltInCommands {

    /** The commands in [words], `help` listing whatever [console] answers when it is typed. */
    fun of(console: GameConsole, words: Strings): List<ConsoleCommand> = listOf(
        ConsoleCommand(name = "help", summary = words.text("console.cmd.help")) { print ->
            val listed = console.commands.value.filter { it.listed }
            val width = listed.maxOfOrNull { it.name.length } ?: 0
            print(words.text("console.cmd.list"), LogType.INFO)
            listed.forEach { print("  ${it.name.padEnd(width)}  ${it.summary}", LogType.INFO) }
            print("  ${words.text("console.cmd.more")}", LogType.INFO)
        },
        ConsoleCommand(name = "mem", summary = words.text("console.cmd.mem")) { print ->
            MemoryLines.summary(MemoryReport.collect(), words).forEach { print(it, LogType.INFO) }
        },
        ConsoleCommand(name = "mem full", summary = words.text("console.cmd.mem.full")) { print ->
            MemoryLines.full(MemoryReport.collect(withNativeCategories = true), words).forEach { print(it, LogType.INFO) }
        },
        ConsoleCommand(name = "mem gc", summary = words.text("console.cmd.mem.gc")) { print ->
            val (before, after, pauseMs) = MemoryReport.collectAfterGc()
            print(words.text("console.mem.pause", pauseMs), LogType.INFO)
            // Each label padded to the longest of the three, so the numbers stand in one
            // column whatever the words naming them are.
            val used = words.text("console.mem.heap.used")
            val committed = words.text("console.mem.heap.committed")
            val resident = words.text("console.mem.resident")
            val width = maxOf(used.length, committed.length, resident.length)
            print("  ${used.padEnd(width)}  ${before.heap.usedMb} MB -> ${after.heap.usedMb} MB", LogType.INFO)
            print("  ${committed.padEnd(width)}  ${before.heap.committedMb} MB -> ${after.heap.committedMb} MB", LogType.INFO)
            after.rssMb?.let { rss -> print("  ${resident.padEnd(width)}  ${before.rssMb ?: rss} MB -> $rss MB", LogType.INFO) }
            print("  ${words.text("console.mem.holds", after.heap.usedMb)}", LogType.INFO)
        },
        ConsoleCommand(
            name = "stop the reality!",
            summary = "",
            aliases = listOf("stop the reality", "stop the world"),
            listed = false,
        ) { print ->
            val (before, after, pauseMs) = MemoryReport.collectAfterGc()
            val reclaimed = (before.heap.usedMb - after.heap.usedMb).coerceAtLeast(0)
            print(words.text("console.reality.stopped", pauseMs), LogType.WARN)
            print("  ${words.text("console.reality.survived", after.heap.usedMb, reclaimed)}", LogType.INFO)
            print(words.text("console.reality.resumed"), LogType.INFO)
        },
    )
}

/**
 * Runs [command], and says so in the console when it throws. Off the typing thread the failure would otherwise reach
 * only the scope's exception handler, and the person who typed the line would watch their echo and then nothing at all.
 */
internal fun runReporting(command: ConsoleCommand, print: (String, LogType) -> Unit) {
    try {
        command.run(print)
    } catch (e: Throwable) {
        print("${command.name} failed: ${e::class.simpleName}: ${e.message}", LogType.ERROR)
        LoggerFactory.getLogger("ConsoleCommands").warn("Console command {} failed", command.name, e)
    }
}

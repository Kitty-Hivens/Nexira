package dev.hivens.console

import dev.hivens.console.api.ConsoleCommand
import dev.hivens.console.api.GameConsole
import dev.hivens.console.api.LogType
import dev.hivens.core.diag.MemoryReport
import org.slf4j.LoggerFactory

/**
 * The commands the console answers with nothing else brought in. What another part of the launcher answers, the
 * developer overlay's toggle or a restart say, it adds itself ([GameConsole.addCommand]).
 *
 * The console matches the whole typed line against the keys, so a multi-word name is a name and needs no argument
 * parser: "mem full" is simply a second entry.
 *
 * The memory commands exist because the numbers that matter are host-dependent. Heap ceiling, collector thread count
 * and region size are all derived from the machine's RAM and cores, so a measurement taken on one computer says little
 * about anyone else's, and the person who can answer "is this build heavy on your hardware" is the person running it.
 */
internal object BuiltInCommands {

    /** The commands, `help` listing whatever [console] answers when it is typed. */
    fun of(console: GameConsole): List<ConsoleCommand> = listOf(
        ConsoleCommand(name = "help", summary = "list what the console understands") { print ->
            val listed = console.commands.value.filter { it.listed }
            val width = listed.maxOfOrNull { it.name.length } ?: 0
            print("console commands", LogType.INFO)
            listed.forEach { print("  ${it.name.padEnd(width)}  ${it.summary}", LogType.INFO) }
            print("  not everything the console answers to is on this list", LogType.INFO)
        },
        ConsoleCommand(name = "mem", summary = "what this process costs on this machine") { print ->
            MemoryReport.summaryLines(MemoryReport.collect()).forEach { print(it, LogType.INFO) }
        },
        ConsoleCommand(name = "mem full", summary = "the same, broken down by mapping and by jvm category") { print ->
            MemoryReport.fullLines(MemoryReport.collect(withNativeCategories = true)).forEach { print(it, LogType.INFO) }
        },
        ConsoleCommand(name = "mem gc", summary = "collect, then report what survived") { print ->
            val (before, after, pauseMs) = MemoryReport.collectAfterGc()
            print("collected in $pauseMs ms of stopped time", LogType.INFO)
            print("  heap used      ${before.heap.usedMb} MB -> ${after.heap.usedMb} MB", LogType.INFO)
            print("  heap committed ${before.heap.committedMb} MB -> ${after.heap.committedMb} MB", LogType.INFO)
            after.rssMb?.let { rss -> print("  resident       ${before.rssMb ?: rss} MB -> $rss MB", LogType.INFO) }
            print("  ${after.heap.usedMb} MB is what the launcher actually holds", LogType.INFO)
        },
        ConsoleCommand(
            name = "stop the reality!",
            summary = "",
            aliases = listOf("stop the reality", "stop the world"),
            listed = false,
        ) { print ->
            val (before, after, pauseMs) = MemoryReport.collectAfterGc()
            val reclaimed = (before.heap.usedMb - after.heap.usedMb).coerceAtLeast(0)
            print("reality stopped for $pauseMs ms", LogType.WARN)
            print("  ${after.heap.usedMb} MB survived, $reclaimed MB did not", LogType.INFO)
            print("reality resumed. the world is concurrent again", LogType.INFO)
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

package dev.hivens.budget

import com.sun.management.OperatingSystemMXBean
import dev.hivens.platform.api.Platform
import java.lang.management.ManagementFactory
import java.lang.reflect.InvocationTargetException
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import javax.management.ObjectName
import kotlin.concurrent.thread
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.io.path.exists
import kotlin.io.path.readLines
import kotlin.io.path.useLines
import kotlin.io.path.writeText

/**
 * Starts the launcher whose place it took in `boot.conf`, leaves it alone, and writes down what it cost.
 *
 * The launcher is not told: it runs on this thread, as it would have, and what it costs is asked of the JVM and the
 * system. The words are `key=value`, and what follows `--` is the launcher's.
 */
fun main(args: Array<String>) {
    val own = args.takeWhile { it != "--" }.associate { it.substringBefore('=') to it.substringAfter('=') }
    fun word(name: String) = own[name] ?: error("the budget was started without $name")
    val budget = Budget(word("frames").toDouble(), word("processor").toDouble(), word("memory").toInt())
    val place = Path.of(word("place"))

    thread(isDaemon = true, name = "budget") {
        val verdict = runCatching { watch(word("settle").toLong(), word("watch").toLong()) }
            .fold({ report(word("name"), budget, it, place) }, { "FAILED\n\n${word("name")}: ${it.message ?: it}\n" })
        place.resolve("verdict.md").writeText(verdict)
        // Halted rather than asked to leave: a launcher that will not close is not what is being judged.
        Runtime.getRuntime().halt(0)
    }
    val application = Class.forName(word("application"), true, Thread.currentThread().contextClassLoader)
    try {
        application.getMethod("main", Array<String>::class.java).invoke(null, args.dropWhile { it != "--" }.drop(1).toTypedArray())
    } catch (e: InvocationTargetException) {
        throw e.targetException
    }
}

private class Seen(val cost: Cost, val peak: Int?, val threads: List<Pair<String, Double>>)

private fun watch(settle: Long, seconds: Long): Seen {
    Thread.sleep(settle * 1000)
    // Asked for this late because the one who asks first makes the windowing system, and that is the launcher's to do.
    val platform = Platform.found
    val frames = AtomicLong()
    val turning = CountDownLatch(1)
    platform.main.dispatch(EmptyCoroutineContext) {
        platform.onFrame { frames.incrementAndGet() }
        turning.countDown()
    }
    check(turning.await(10, TimeUnit.SECONDS)) { "the window loop does not turn, so there is no launcher to judge" }

    val system = ManagementFactory.getOperatingSystemMXBean() as OperatingSystemMXBean
    val threads = ManagementFactory.getThreadMXBean()
    fun byThread() = threads.allThreadIds.associateWith { threads.getThreadCpuTime(it) }
    val before = byThread()
    val drawn = frames.get()
    val busy = system.processCpuTime
    val from = System.nanoTime()
    val resident = buildList {
        repeat(seconds.toInt()) {
            Thread.sleep(1000)
            residentMegabytes()?.let(::add)
        }
    }.sorted()
    val span = (System.nanoTime() - from).toDouble()
    fun share(nanos: Long) = nanos * 100 / span
    val cost = Cost(
        frames = (frames.get() - drawn) * 1e9 / span,
        processor = share(system.processCpuTime - busy),
        memory = resident.getOrNull(resident.size / 2),
    )
    val busiest = byThread().mapNotNull { (id, time) ->
        threads.getThreadInfo(id)?.let { it.threadName to share(time - (before[id] ?: 0)) }
    }
    return Seen(cost, resident.lastOrNull(), busiest.filter { it.second >= 0.05 }.sortedByDescending { it.second }.take(6))
}

private val STATUS = Path.of("/proc/self/status")

private fun residentMegabytes(): Int? = STATUS.takeIf { it.exists() }?.readLines()
    ?.firstOrNull { it.startsWith("VmRSS:") }?.filter(Char::isDigit)?.toInt()?.div(1024)

private fun report(name: String, budget: Budget, seen: Seen, place: Path): String {
    val lines = budget.judge(seen.cost)
    val split = shares(place)
    place.resolve("modules.tsv").writeText(split.joinToString("\n", "module\tclasses\tlive KB\n", "\n") { "${it.module}\t${it.classes}\t${it.heap / 1024}" })
    return buildString {
        appendLine(if (lines.all { it.holds }) "HOLDS" else "FAILED")
        appendLine()
        appendLine("### $name at rest")
        appendLine()
        table(listOf("", "measured", "limit", ""), lines.map { listOf(it.what, it.measured, it.limit, if (it.holds) "" else "over") })
        appendLine()
        appendLine("Memory at its highest: ${seen.peak ?: "unknown"} MB. Live heap: ${split.sumOf { it.heap } / 1024 / 1024} MB. Classes: ${split.sumOf { it.classes }}.")
        appendLine()
        table(listOf("thread", "% of a core"), seen.threads.map { (thread, share) -> listOf(thread, share.short()) })
        appendLine()
        table(listOf("module", "classes", "live KB"), split.take(15).map { listOf(it.module, "${it.classes}", "${it.heap / 1024}") })
    }
}

/** Asked after the measuring, since counting live objects makes the collector run. */
private fun shares(place: Path): List<Share> {
    val histogram = ManagementFactory.getPlatformMBeanServer().invoke(
        ObjectName("com.sun.management:type=DiagnosticCommand"), "gcClassHistogram",
        arrayOf<Any?>(emptyArray<String>()), arrayOf(Array<String>::class.java.name),
    ) as String
    val log = place.resolve("classes.log")
    if (!Files.exists(log)) return emptyList()
    return log.useLines { shares(it, histogram.lineSequence()) }
}

private fun StringBuilder.table(head: List<String>, rows: List<List<String>>) {
    val widths = head.indices.map { i -> maxOf(3, (rows + listOf(head)).maxOf { it[i].length }) }
    fun row(cells: List<String>) = appendLine(cells.withIndex().joinToString(" | ", "| ", " |") { (i, cell) -> cell.padEnd(widths[i]) })
    row(head)
    appendLine(widths.joinToString("|", "|", "|") { "-".repeat(it + 2) })
    rows.forEach(::row)
}

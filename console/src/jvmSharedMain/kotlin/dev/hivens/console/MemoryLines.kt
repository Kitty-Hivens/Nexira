package dev.hivens.console

import dev.hivens.core.diag.MemoryReport
import dev.hivens.i18n.api.Strings

/**
 * What `mem` and `mem full` print, named from the console's own words.
 *
 * The report used to be written where it was measured, in the core, which is the
 * loader and carries no table of words and cannot carry one. So `mem gc`, whose
 * lines were already the console's, answered a reader in their language while the
 * two commands beside it answered in English. Two commands of one family in two
 * languages is worse than either choice made whole.
 *
 * What the core answers now is the measurement, a mapping bucket named by an id,
 * and the one thing here that is a format rather than prose, the uptime.
 *
 * Two vocabularies are deliberately left as they arrive. The jvm's own native
 * categories are its words for its own insides, and what ergonomics chose is a
 * list of flag names. Translating either would invent a second name for a thing
 * whose only name is the one the runtime prints.
 */
internal object MemoryLines {

    /**
     * The short report: what it costs now, and what the host talked the jvm into.
     * [withHint] is false when the long report follows, which already contains
     * everything the hint would point at.
     */
    fun summary(s: MemoryReport.Snapshot, w: Strings, withHint: Boolean = true): List<String> = buildList {
        add(w.text("console.mem.title"))

        add(row(w, "host", listOfNotNull(
            s.hostRamMb?.let { w.text("console.mem.ram", it) } ?: w.text("console.mem.ram.unknown"),
            w.text("console.mem.threads", s.cpuThreads),
            s.cpuCores?.let { w.text("console.mem.cores", it) },
        )))

        add(row(w, "process", listOfNotNull(
            s.rssMb?.let { w.text("console.mem.rss", it) } ?: w.text("console.mem.rss.unknown"),
            s.pssMb?.let { w.text("console.mem.pss", it) },
            w.text("console.mem.threads", s.threads),
            w.text("console.mem.uptime", MemoryReport.formatDuration(s.uptimeMs)),
        )))

        add(row(w, "heap", listOfNotNull(
            w.text("console.mem.used", s.heap.usedMb),
            w.text("console.mem.committed", s.heap.committedMb),
            s.heap.maxMb?.let { w.text("console.mem.ceiling", it) },
        )))

        if (s.pools.isNotEmpty()) {
            add(row(w, "offheap", s.pools.map { w.text("console.mem.pool", it.name.lowercase(), it.committedMb) } +
                w.text("console.mem.direct", s.directBufferMb)))
        }

        if (s.mappings.isNotEmpty()) {
            add(row(w, "resident", listOf(
                w.text("console.mem.anon", s.anonymousMb),
                w.text("console.mem.filebacked", s.fileBackedMb) + " " + w.text("console.mem.evictable"),
            )))
        }

        s.classesLoaded?.let { add(row(w, "classes", listOf(w.text("console.mem.classes", it)))) }
        s.collectors.forEach {
            add(row(w, "gc", listOf(w.text("console.mem.gc.line", it.name, it.collections, it.totalPauseMs))))
        }
        if (withHint) add(row(w, "more", listOf(w.text("console.mem.more"))))
    }

    /** The long report: where every resident megabyte is, and which knobs are in force. */
    fun full(s: MemoryReport.Snapshot, w: Strings): List<String> = buildList {
        addAll(summary(s, w, withHint = false))

        if (s.mappings.isNotEmpty()) {
            add("")
            add(w.text("console.mem.breakdown"))
            val named = s.mappings.sortedByDescending { it.usedMb }.map { mapName(w, it.name) to it.usedMb }
            val width = named.maxOf { it.first.length }
            named.forEach { (name, mb) -> add("  ${name.padEnd(width)}  ${w.text("console.mem.mb", mb)}") }
            add("  ${w.text("console.mem.breakdown.note")}")
        }

        if (s.nativeCategories.isNotEmpty()) {
            add("")
            add(w.text("console.mem.native"))
            val shown = s.nativeCategories.sortedByDescending { it.committedMb }.take(NATIVE_ROWS)
            val width = shown.maxOf { it.name.length }
            shown.forEach { add("  ${it.name.padEnd(width)}  ${w.text("console.mem.mb", it.committedMb)}") }
        } else {
            add("")
            add(w.text("console.mem.native.off"))
        }

        if (s.ergonomics.isNotEmpty()) {
            add("")
            add(w.text("console.mem.ergonomics"))
            val width = s.ergonomics.maxOf { it.first.length }
            s.ergonomics.forEach { (name, value) -> add("  ${name.padEnd(width)}  $value") }
        }
    }

    /**
     * One row of the summary: its label in the left column, then its parts.
     *
     * The label is padded to the longest of them all rather than to a number
     * written here, since how long "off heap" is depends on the language and a
     * column measured in English is ragged in every other.
     */
    private fun row(w: Strings, id: String, parts: List<String>): String {
        val label = w.text("console.mem.label.$id")
        return "  ${label.padEnd(labelWidth(w))}  ${parts.joinToString(", ")}"
    }

    private fun labelWidth(w: Strings): Int = LABELS.maxOf { w.text("console.mem.label.$it").length }

    /**
     * What a mapping bucket is called, by the id the core groups it under. An id
     * with no word is shown as itself, so a bucket added to the core without a
     * word here reads as its id instead of vanishing.
     */
    private fun mapName(w: Strings, id: String): String =
        w.text("console.mem.map.$id").takeIf { it != "console.mem.map.$id" } ?: id

    private val LABELS = listOf("host", "process", "heap", "offheap", "resident", "classes", "gc", "more")

    /** How many of the jvm's own categories are worth printing before it is a dump. */
    private const val NATIVE_ROWS = 12
}

package dev.hivens.packs.api

/**
 * Whether each entry is on, by path, as [toggles] have it: one that is not optional always is, and one nobody chose about
 * lies as [placed] says it does on the disk, or as the build has it by default where that is null.
 *
 * A choice a person made is kept with its conflicts: the pack is theirs to break, and [problems] says what is wrong with it.
 */
fun BuildContents.switches(toggles: List<ContentToggle>, placed: (path: String) -> Boolean? = { null }): Map<String, Boolean> {
    val chosen = toggles.associate { it.entryId to it.enabled }
    return entries.associate { entry ->
        entry.path to (!entry.optional || (entry.chosenIn(chosen) ?: placed(entry.path) ?: entry.defaultOn))
    }
}

private fun BuildEntry.chosenIn(chosen: Map<String, Boolean>): Boolean? = chosen[key] ?: formerKeys.firstNotNullOfOrNull(chosen::get)

/** The choice to keep for [switches], one toggle for each optional entry. With none given it is the choice of a fresh install. */
fun BuildContents.toggles(switches: Map<String, Boolean> = emptyMap()): List<ContentToggle> =
    optional.map { ContentToggle(it.key, switches[it.path] ?: it.defaultOn) }

/** [toggles] as this build names its entries, which is what a move to it keeps of the choice. [placed] as in [switches]. */
fun BuildContents.carried(toggles: List<ContentToggle>, placed: (path: String) -> Boolean? = { null }): List<ContentToggle> =
    toggles(switches(toggles, placed))

/**
 * [switches] with the entry at [path] turned [on].
 *
 * One turned on brings on everything it requires, however far that goes, and turns off the optional entries that cannot run
 * beside any of those. One that is not optional is never turned off, and neither is one just brought on: where a build
 * contradicts itself, [problems] says so. One turned off takes nothing with it.
 */
fun BuildContents.switched(switches: Map<String, Boolean>, path: String, on: Boolean): Map<String, Boolean> {
    val next = switches.toMutableMap()
    next[path] = on
    if (!on) return next
    val brought = required(path)
    brought.forEach { next[it] = true }
    for (entry in brought.mapNotNull(byPath::get)) {
        for (other in optional) if (other.path !in brought && entry.cannotRunBeside(other)) next[other.path] = false
    }
    return next
}

/** What is wrong with an entry in a choice of what is on. */
sealed interface EntryProblem {
    /** The entry the problem is with. */
    val other: BuildEntry

    /** Both are on and cannot run together. */
    data class ConflictsWith(override val other: BuildEntry) : EntryProblem

    /** It is on and requires [other], which is off. */
    data class NeedsDisabled(override val other: BuildEntry) : EntryProblem

    /** It is off and [other], which is on, requires it. */
    data class NeededBy(override val other: BuildEntry) : EntryProblem
}

/** What is wrong with the entries under [switches], by path, both sides of each problem told. One with nothing wrong is absent. */
fun BuildContents.problems(switches: Map<String, Boolean>): Map<String, List<EntryProblem>> {
    fun on(entry: BuildEntry) = !entry.optional || (switches[entry.path] ?: entry.defaultOn)
    val found = LinkedHashMap<String, MutableList<EntryProblem>>()
    fun tell(entry: BuildEntry, problem: EntryProblem) = found.getOrPut(entry.path) { mutableListOf() }.add(problem)
    // Only these can stand in another's way, and a pack of three hundred files has a handful of them.
    val excluded = entries.flatMapTo(HashSet()) { it.excludes }
    val picky = entries.filter { it.role != null || it.excludes.isNotEmpty() || it.path in excluded }
    for (entry in entries) {
        if (!on(entry)) continue
        for (other in picky) if (on(other) && entry.cannotRunBeside(other)) tell(entry, EntryProblem.ConflictsWith(other))
        for (needed in entry.requires.mapNotNull(byPath::get)) {
            if (on(needed)) continue
            tell(entry, EntryProblem.NeedsDisabled(needed))
            tell(needed, EntryProblem.NeededBy(entry))
        }
    }
    return found
}

private fun BuildEntry.cannotRunBeside(other: BuildEntry): Boolean =
    path != other.path && ((role != null && role == other.role) || other.path in excludes || path in other.excludes)

/** [path] and everything it requires. A circle of requirements ends. */
private fun BuildContents.required(path: String): Set<String> {
    val found = LinkedHashSet<String>()
    val left = ArrayDeque(listOf(path))
    while (left.isNotEmpty()) {
        val next = left.removeLast()
        if (found.add(next)) byPath[next]?.requires.orEmpty().filterTo(left) { it in byPath }
    }
    return found
}

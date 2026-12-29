package dev.hivens.jvm

/**
 * Which Java has the `-XX` options that [JvmConfig] writes, where not every one does.
 *
 * An option a Java does not have is not ignored there but refused, `Unrecognized VM option`, and the game does not start.
 * The arguments of a pack are kept as text and outlive the Java they were written for: a pack moves to another one with
 * its version of the game, its loader or a path a person set.
 */
object JavaFlags {
    /** The majors that have each option, by its name. */
    private val HAD_BY: Map<String, IntRange> = mapOf(
        // Before 21 ZGC has no generations, and after 23 it has no other mode: 25 still takes the name with a warning, 27 does not.
        "ZGenerational" to 21..23,
        "UseZGC" to 11..Int.MAX_VALUE,
        "UseShenandoahGC" to 11..Int.MAX_VALUE,
        "ShenandoahGCHeuristics" to 11..Int.MAX_VALUE,
        "ArchiveClassesAtExit" to 13..Int.MAX_VALUE,
        "SharedArchiveFile" to 10..Int.MAX_VALUE,
        "AutoSharedArchiveAtExit" to IntRange.EMPTY,
    )

    /** The options that some builds of an older Java have as well, by whoever built it. */
    private val BACKPORTED: Set<String> = setOf("UseShenandoahGC", "ShenandoahGCHeuristics")

    /** Whether Java [javaMajor] has the option [name], which is true of every option not known to be bound to some. */
    fun has(name: String, javaMajor: Int): Boolean = HAD_BY[name]?.contains(javaMajor) ?: true

    /** The ones of [args] that Java [javaMajor] does not have. */
    fun refusedBy(javaMajor: Int, args: List<String>): List<String> = args.filter { arg ->
        val name = nameOf(arg)
        name != null && !has(name, javaMajor) && !(name == "SharedArchiveFile" && UNLOCK_DIAGNOSTIC in args)
    }

    /** Whether [arg], one a Java is held not to have, is in some builds of it, so that only the Java itself can tell. */
    fun variesByBuild(arg: String): Boolean = nameOf(arg) in BACKPORTED

    private fun nameOf(arg: String): String? =
        if (arg.startsWith("-XX:")) arg.removePrefix("-XX:").trimStart('+', '-').substringBefore('=') else null

    /** Admits `SharedArchiveFile` on a Java that has it as a diagnostic option. */
    private const val UNLOCK_DIAGNOSTIC = "-XX:+UnlockDiagnosticVMOptions"
}

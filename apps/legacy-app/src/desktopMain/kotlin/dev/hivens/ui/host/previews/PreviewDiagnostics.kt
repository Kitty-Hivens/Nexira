package dev.hivens.ui.host.previews

/**
 * What the gallery was doing when the interface died, for the shell's recovery to put in the log beside the crash.
 *
 * `IllegalArgumentException: LayoutNode N not found in RectList` could not be reproduced on a bench: three drives of
 * the shape that the measured stack shows, with the transition restarted before it settles and with a lazy grid
 * reusing its nodes, came back clean. So the question moved from "what shape does it" to "what was running at the
 * time", and the gallery is the one thing in the launcher that composes code from another module in a second
 * composition while the first one is being measured.
 *
 * Read by [dev.hivens.ui.runShellWithRecovery] and by nothing else. Written from the composition thread and read from
 * the same one after it threw, so the volatiles are there for a reader on another thread rather than for ordering.
 */
internal object PreviewDiagnostics {

    /** How many hosts have been built since the launcher started. One per gallery, rebuilt when its locals change. */
    @Volatile
    var hostsBuilt: Int = 0

    /** Scenes the live pool holds now, and how many it has built since. */
    @Volatile
    var scenesHeld: Int = 0

    @Volatile
    var scenesBuilt: Int = 0

    /** Previews drawn since the launcher started. */
    @Volatile
    var drawn: Int = 0

    /** The kind being drawn right now, or null between tiles. */
    @Volatile
    var drawing: String? = null

    /** The last kind drawn, which is still named after the drawing ends. */
    @Volatile
    var lastKind: String? = null

    /** Everything above in one line, for the crash log. */
    fun line(): String =
        "previews: hosts=$hostsBuilt scenes=$scenesHeld/$scenesBuilt drawn=$drawn " +
            "drawing=${drawing ?: "none"} last=${lastKind ?: "none"}"
}

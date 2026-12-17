package dev.hivens.system.api

/**
 * What the host the launcher runs on can do for it, asked before it is offered.
 *
 * A desktop can put a menu entry in the desktop, move the data directory on the next start and restart into recovery.
 * A phone does none of those, and a screen that offers one of them there would be offering something that fails. Each
 * capability has a flag, and a screen draws the control only where it is set. Every default says "not supported", so a
 * host that supplies nothing gets nothing offered. Paths are the platform's file paths as text.
 */
interface HostActions {
    val menuEntrySupported: Boolean get() = false

    /** Installs the menu entry and answers where it was written. Blocking. Only asked while [menuEntrySupported]. */
    fun installMenuEntry(): Result<String> = Result.failure(UnsupportedOperationException("no menu entry on this host"))

    val dataDirMoveSupported: Boolean get() = false

    /** True when the move is scheduled for the next start. Only asked while [dataDirMoveSupported]. */
    fun scheduleDataDirMove(source: String, target: String): Boolean = false

    val restartSupported: Boolean get() = false

    /** Hiding the launcher into the tray once the game is up. */
    val hideAfterLaunchSupported: Boolean get() = false

    /** Arms the recovery marker under the data directory [dataDir] and restarts. Only asked while [restartSupported]. */
    fun restartIntoRecovery(dataDir: String) = Unit

    /** Starts the launcher again as it is, through the launcher as it was installed. Only asked while [restartSupported]. */
    fun restart() = Unit
}

/** A host that supplies nothing. */
object NoHostActions : HostActions

/**
 * The machine as the launcher reads it once a run: the system and the runtime it sits on, the processor, and the
 * memory. Zero memory means the system could not say, which a reader shows as unknown rather than as a figure made up.
 */
data class MachineFacts(
    /** The system's name, version and architecture in one line, as reports carry it. */
    val os: String,
    val javaVersion: String,
    val javaVendor: String,
    val ramMb: Int,
    /** The swap, null where the system does not say. */
    val swapMb: Int?,
    val cpu: ProcessorFacts,
) {
    companion object {
        /** What is shown until the facts are read: everything unknown but the thread count. */
        fun unknown(threads: Int): MachineFacts = MachineFacts("", "", "", 0, null, ProcessorFacts(null, threads, null, null))
    }
}

/**
 * The main screen as the host reports it, which is the screen a window with nowhere else to go opens on.
 *
 * The host and nobody else, for the same reason the render backend comes from there: only the thing that talks to the
 * windowing system knows, and a reader that worked it out for itself would be reading whatever the runtime happens to
 * answer rather than what the launcher is actually drawn on. The main screen rather than every screen, because this is
 * a readout of the machine and not a placement question. Where a window sits is the window's own business.
 *
 * [widthPx] and [heightPx] are PIXELS, the screen's own, so a dense screen says what it really holds. [scale] is what
 * the desktop says it scales contents by, which is a different question and not a conversion between the two: on a
 * system where a scale belongs to a surface rather than to a screen, it is 1 whatever the screen is.
 *
 * Zero width means the host said nothing, which a reader shows as unknown rather than as a figure made up.
 */
data class ScreenFacts(
    val widthPx: Int,
    val heightPx: Int,
    val scale: Float,
    /** How many times a second the screen shows a new picture, 0 where the system does not say. */
    val refreshHz: Float,
) {
    companion object {
        /** What is shown until the host says, and on a host that never does. */
        val unknown: ScreenFacts = ScreenFacts(0, 0, 1f, 0f)
    }
}

/** The processor: its cores where the system says, its threads, and its clock range in MHz where it says. */
data class ProcessorFacts(
    val physicalCores: Int?,
    val logicalThreads: Int,
    val minMhz: Int?,
    val maxMhz: Int?,
)

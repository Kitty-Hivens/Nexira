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

/** The processor: its cores where the system says, its threads, and its clock range in MHz where it says. */
data class ProcessorFacts(
    val physicalCores: Int?,
    val logicalThreads: Int,
    val minMhz: Int?,
    val maxMhz: Int?,
)

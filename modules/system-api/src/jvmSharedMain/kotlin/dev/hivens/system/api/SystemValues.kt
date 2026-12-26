package dev.hivens.system.api

/**
 * What the host can do. Each action has a `...Supported` flag, and a screen shows its control only where the flag is
 * true. All defaults are unsupported. Call an action only while its flag is true. Paths are platform file paths.
 */
interface HostActions {
    val menuEntrySupported: Boolean get() = false

    /** Whether the desktop menu has an entry that starts this launcher. Reads files, so not on the drawing thread. */
    val menuEntryInstalled: Boolean get() = false

    /** Installs the desktop menu entry and returns its path. Blocking. */
    fun installMenuEntry(): Result<String> = Result.failure(UnsupportedOperationException("no menu entry on this host"))

    val dataDirMoveSupported: Boolean get() = false

    /** Schedules a data folder move for the next start. False when it could not be scheduled. */
    fun scheduleDataDirMove(source: String, target: String): Boolean = false

    val restartSupported: Boolean get() = false

    /** True when the launcher can hide to the tray once the game runs. */
    val hideAfterLaunchSupported: Boolean get() = false

    /** Sets the recovery marker in [dataDir] and restarts. Needs [restartSupported]. */
    fun restartIntoRecovery(dataDir: String) = Unit

    /** Restarts the launcher through its installed entry point. Needs [restartSupported]. */
    fun restart() = Unit
}

/** A host that offers no action. */
object NoHostActions : HostActions

/**
 * Machine facts, read once per run. [os] is name, version and architecture in one line. [ramMb] 0 and [swapMb] null
 * mean unknown.
 */
data class MachineFacts(
    val os: String,
    val javaVersion: String,
    val javaVendor: String,
    val ramMb: Int,
    val swapMb: Int?,
    val cpu: ProcessorFacts,
) {
    companion object {
        /** All unknown except the thread count. Shown until the facts are read. */
        fun unknown(threads: Int): MachineFacts = MachineFacts("", "", "", 0, null, ProcessorFacts(null, threads, null, null))
    }
}

/**
 * The main screen, as the host reports it.
 *
 * - [widthPx], [heightPx]: physical pixels. Width 0 means unknown.
 * - [scale]: the desktop's content scale. Not a conversion: on Wayland it is 1 whatever the screen.
 * - [refreshHz]: refresh rate, 0 where unknown.
 */
data class ScreenFacts(
    val widthPx: Int,
    val heightPx: Int,
    val scale: Float,
    val refreshHz: Float,
) {
    companion object {
        /** Shown until the host reports, and on a host that never does. */
        val unknown: ScreenFacts = ScreenFacts(0, 0, 1f, 0f)
    }
}

/** The processor. Null fields are unknown. Clock values in MHz. */
data class ProcessorFacts(
    val physicalCores: Int?,
    val logicalThreads: Int,
    val minMhz: Int?,
    val maxMhz: Int?,
)

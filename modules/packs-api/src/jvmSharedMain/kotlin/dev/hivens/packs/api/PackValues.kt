package dev.hivens.packs.api

/**
 * Where a pack comes from: the id of its source and the pack's id there, with the
 * build it points at where it points at one. [origin] is the source's id exactly as the
 * pack's record carries it, `Local` for a pack of the user's own and otherwise the id a
 * source module declares, and a reader treats one it does not know as a source whose
 * module is not brought in.
 */
data class PackSource(
    val origin: String,
    val id: String,
    val version: String? = null,
)

/**
 * One installed pack as a widget reads it. Plain data, a copy of the record as it
 * was when the library last changed.
 */
data class PackView(
    /** The pack's own id, which every pack command takes. */
    val id: String,
    val name: String,
    /** The source it was installed from. */
    val source: PackSource,
    /** The source it was detached or duplicated from, when it was. Its art is that source's. */
    val forkedFrom: PackSource? = null,
    /** The build installed, as its source labels it, or null when nothing has said. */
    val packVersion: String? = null,
    /** The Minecraft version the build runs, or null before the pack was first prepared. */
    val gameVersion: String? = null,
    /** The mod loader the build runs, `vanilla` included, or null before the pack was first prepared. */
    val loader: String? = null,
    val loaderVersion: String? = null,
    /**
     * The icon and the wide banner, null where the pack has none. What its source publishes now, or else what was
     * captured at install or lies in the pack's folder, so an address can be a file of this machine.
     */
    val iconUrl: String? = null,
    val bannerUrl: String? = null,
    /** The name of the pack's own folder under the launcher's instances folder. */
    val folder: String,
    /** When it was installed, in seconds since the epoch. */
    val createdAtEpochSecond: Long,
    /** When it was last played, in seconds since the epoch, or 0 when it never was. */
    val lastPlayedEpochSecond: Long = 0,
    /** Time spent in the game across every session. */
    val playtimeSeconds: Long = 0,
    /** Whether the pack follows its source's latest build, rather than staying on the one installed. */
    val followLatest: Boolean = true,
    /** Whose account its game is played by, or null before the pack was first prepared. */
    val playedBy: PlayedBy? = null,
)

/** Whose account the game of a pack is played by: one of [provider], by its key in the accounts API, or where that is null any that is a licence of the game. */
data class PlayedBy(val provider: String?)

/** Where the launch of one pack stands. Absent from [PackKeys.Launches] when nothing is in flight. */
sealed interface PackLaunch {
    data object Preparing : PackLaunch

    /** Fetching files, [progress] the share done, or null when the size is not known yet. */
    data class Downloading(val progress: Float?) : PackLaunch

    data object Running : PackLaunch

    /** Asked to end, and the game has not gone yet. */
    data object Stopping : PackLaunch

    data object Failed : PackLaunch
}

/** One build of a catalogue pack to install, by the source's id (see [PackSource.origin]) and its ids there. */
data class InstallRequest(
    /** The source's id exactly as a record carries it. Another spelling, `mirror` for `Mirror` say, names no source. */
    val origin: String,
    val packId: String,
    val versionId: String,
)

/** One pack install, running or finished and not yet dismissed. */
data class InstallView(
    /** What [PackKeys.DismissInstall] and [PackKeys.CancelInstall] take. */
    val key: String,
    /** The id of the source it is installed from, as [PackSource.origin] gives it. */
    val origin: String,
    val packId: String,
    val versionId: String,
    val title: String,
    val iconUrl: String? = null,
    val status: InstallStatus,
)

/** Where one install stands. */
sealed interface InstallStatus {
    data class Running(val done: Int, val total: Int, val file: String) : InstallStatus

    /** Installed, as the pack with [packId] in the library. */
    data class Succeeded(val packId: String) : InstallStatus

    /**
     * Not installed. [message] is the machine's own words, for a log and not for a screen. [refusedLoader] names the
     * loader, as a pack's record spells it, where the reason is that this device cannot install that one, and [archive]
     * what is wrong with the file of an import where that is the reason.
     */
    data class Failed(val message: String, val refusedLoader: String? = null, val archive: ArchiveFault? = null) : InstallStatus

    data object Cancelled : InstallStatus
}

/** What the launcher last learned about a newer build of one pack. */
sealed interface PackUpdateView {
    data object Checking : PackUpdateView

    data object UpToDate : PackUpdateView

    /** Moved on its own to [toVersion]. */
    data class Updated(val toVersion: String) : PackUpdateView

    /**
     * Another build is there and waits for the player. [direction] is [UpdateDirection.Older] where the source moved its
     * latest back. [held] says the player asked to stay on the build they have, so nothing needs to ask for their
     * attention. [plan] is what the move would do to the files, null where nobody measured it or the source cannot say.
     */
    data class Pending(
        val toVersion: String,
        val direction: UpdateDirection,
        val compat: CompatChange,
        val held: Boolean = false,
        val plan: UpdatePlan? = null,
    ) : PackUpdateView

    data class Failed(val reason: String) : PackUpdateView
}

/** The last operation on one pack: what it is and where it stands. */
data class PackOperationView(val kind: PackOperationKind, val status: OperationStatus) {
    val isRunning: Boolean get() = status is OperationStatus.Running
}

/** What is done to an installed pack. */
enum class PackOperationKind {
    /** Moving it to another build, forward or back, and back to a snapshot. */
    Update,

    /** Putting the files of its build right. */
    Repair,

    /** Putting a detached pack back on its source. */
    Reattach,

    /** Making it the player's own, with no source. */
    Detach,

    /** Asking its source for another build. Changes nothing, and what it learns is in [PackKeys.Updates]. */
    Check,

    Delete,
}

/** Where an operation stands: under way, done, or ended without doing what it was asked. */
sealed interface OperationStatus {
    /** Under way, [done] of [total] steps, [total] 0 while the size is not known. */
    data class Running(val done: Int, val total: Int, val file: String = "") : OperationStatus

    /** Done. [version] is the build the pack is now on, for an operation that moves it. */
    data class Done(val version: String? = null) : OperationStatus

    /** A repair that ran to its end. [failed] names the files it could not put right, for the player to place by hand. */
    data class Repaired(val checked: Int, val repaired: Int, val failed: List<String> = emptyList()) : OperationStatus

    /** Something went wrong. [message] is the machine's own words. */
    data class Failed(val message: String) : OperationStatus

    /** Not started: [by] holds the pack. */
    data class Refused(val by: InstanceWork) : OperationStatus

    /** Not started: the pack's game is running. */
    data object GameRunning : OperationStatus

    /** A reattach not done: the pack no longer measures as the preview the player confirmed. Nothing was touched. */
    data object PreviewStale : OperationStatus

    /** A delete that left files behind, so the pack stays listed. */
    data object Incomplete : OperationStatus

    /** Stopped by the launcher on its way out. */
    data object Cancelled : OperationStatus

    /**
     * Not done, and nothing was touched: no module that is loaded brings the source [origin] where [operation] is null,
     * or the source is loaded and cannot do [operation].
     */
    data class SourceRefused(val origin: String, val operation: SourceOperation? = null) : OperationStatus
}

/** The build [build] of its source, by [PackBuild.key], to put the pack [packId] on. */
data class SwitchRequest(val packId: String, val build: String)

/** The snapshot [snapshotId] of the pack [packId] to go back to. */
data class RollbackRequest(val packId: String, val snapshotId: String)

/** What the sources of one pack let be done to it now. */
data class PackAbilities(
    /** Whether its files can be measured against its build and put right. */
    val repair: Boolean = false,
    /** Where a detached pack goes back to, null for one that cannot. */
    val reattach: ReattachTarget? = null,
    /** Whether a detach could be undone. */
    val detachUndoable: Boolean = true,
)

/** The source a detached pack came from, [source] as a player reads it. Not [loaded], it takes the pack back once its module is. */
data class ReattachTarget(val source: String, val loaded: Boolean = true)

/** A detached pack to put back on its source, and the confirmation of the preview the player agreed to. */
data class ReattachRequest(val packId: String, val confirmation: ReattachConfirmation)

/** Where the comparison of a detached pack against its source's build stands. */
sealed interface ReattachPreviewView {
    data object Comparing : ReattachPreviewView

    /** The comparison is in. Its [ReattachPreview.confirmation] is what a reattach takes. */
    data class Ready(val preview: ReattachPreview) : ReattachPreviewView

    data class Failed(val message: String) : ReattachPreviewView
}

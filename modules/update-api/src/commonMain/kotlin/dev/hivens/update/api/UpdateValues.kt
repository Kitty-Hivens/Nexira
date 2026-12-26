package dev.hivens.update.api

/**
 * The launcher's own update as it is now, everything a visual needs to draw it: the version that runs and the one being
 * made, what the update is doing ([phase]), each layer of the new set, the line it comes over, when it last looked and
 * when it looks again. Kept by the update across restarts, so a launcher started in the middle of one says where it is.
 */
data class UpdateView(
    /** The version that runs now. */
    val running: String,
    val phase: UpdatePhase,
    /** The version being made or ready, null where there is none. */
    val target: String? = null,
    /** What [target] brings, as its release notes say it, Markdown. Null where none were read. */
    val notes: String? = null,
    /** How pressing [target] is. */
    val urgency: UpdateUrgency = UpdateUrgency.Normal,
    /** Where [target]'s release is published for a person to read, null where there is no such page. */
    val page: String? = null,
    /** The layers of [target], in the order they are made. Empty while no update is under way. */
    val layers: List<LayerView> = emptyList(),
    /** The line the update comes over, null while it fetches nothing. */
    val link: LinkView? = null,
    /** When the update last asked whether there is a newer release, epoch milliseconds. */
    val lastChecked: Long? = null,
    /** When it asks or tries again, epoch milliseconds, null where nothing is planned. */
    val nextAttempt: Long? = null,
)

/** What the update is doing. A change of phase is published at once, unlike the counters inside a phase. */
sealed interface UpdatePhase {
    /**
     * This launcher takes no update of its own, for [reason]: it was built from source, it is updated through the
     * package it was installed from, or it trusts no key to check a release with. Nothing is asked or fetched.
     */
    data class Unavailable(val reason: String) : UpdatePhase

    /** The version that runs is the newest the launcher may take. */
    data object UpToDate : UpdatePhase

    /**
     * [UpdateView.target] is newer and is not built for this computer, so there is nothing to fetch or start. The update
     * goes on asking. Say so rather than nothing: the version that runs is not the newest.
     */
    data object NotBuiltHere : UpdatePhase

    /** Asking the release sources whether there is a newer release. */
    data object Checking : UpdatePhase

    /**
     * [UpdateView.target] is newer and nothing of it is fetched yet: the person decides when, through
     * [UpdateKeys.Fetch]. An update that fetches without asking passes straight on to [Fetching].
     */
    data object Available : UpdatePhase

    /** There is no network at all, and the update waits for one rather than trying. */
    data object WaitingForNetwork : UpdatePhase

    /** Fetching the layers of [UpdateView.target]: [done] of [total] bytes of what has to come over the network. */
    data class Fetching(val done: Long, val total: Long) : UpdatePhase

    /** Putting the new set together and checking every file of it. */
    data object Assembling : UpdatePhase

    /** The new set is made and checked, and runs from the next start. */
    data object Ready : UpdatePhase

    /** The attempt failed for [reason]. [retrying] is whether the update tries again by itself, at [UpdateView.nextAttempt]. */
    data class Failed(val reason: String, val retrying: Boolean) : UpdatePhase

    /**
     * The set of [from] would not start, for [reason] in the person's language, and the launcher went back to the one
     * before it. It is not offered again: the phase lasts until there is another version or [UpdateKeys.Fetch] asks for this one.
     */
    data class RolledBack(val from: String, val reason: String) : UpdatePhase
}

/**
 * Which launcher runs: [set] names the set an update made, null for the launcher as it was installed. [installed] is the
 * file name of the installed launcher, without its folder, which is the person's own, null where nothing says it, a build
 * run from source or a phone.
 */
data class LauncherOrigin(val set: String? = null, val installed: String? = null)

/** How pressing an update is, as the release says. */
sealed interface UpdateUrgency {
    /** An ordinary release. */
    data object Normal : UpdateUrgency

    /** The release, or one between the version that runs and it, fixes something serious. */
    data object Critical : UpdateUrgency

    /**
     * The version that runs is below the oldest one the launcher's sources still serve, for [reason] where they give
     * one, and the person asked to be held to that.
     */
    data class Mandatory(val reason: String?) : UpdateUrgency
}

/** One layer of the set being made: the runtime, the libraries, the launcher's code, the modules. */
data class LayerView(
    /** The layer's id, `runtime`, `libraries`, `app`, `modules`. */
    val id: String,
    val state: LayerState,
    /** How many bytes come over the network for it, zero where it is kept. */
    val size: Long,
    /** How many of [size] have arrived. */
    val done: Long,
    /** Whether only the files the running set lacks come, rather than the whole layer. */
    val patch: Boolean,
    /** The host it comes from, null while it fetches nothing. */
    val source: String? = null,
)

/** Where one layer is. */
enum class LayerState {
    /** The running set holds it unchanged, so it is taken from there and nothing is fetched. */
    Kept,

    /** Not started yet. */
    Waiting,

    /** Coming over the network. */
    Fetching,

    /** Arrived, being unpacked and checked file by file. */
    Unpacking,

    /** In the new set and checked. */
    Done,
}

/**
 * The line the update comes over, as measured while it fetches: the speed now and smoothed over the last while, how
 * the line behaves ([quality]), the size of the pieces asked for, how often it broke and how long is left.
 */
data class LinkView(
    val bytesPerSecond: Long,
    val smoothedBytesPerSecond: Long,
    val quality: LinkQuality,
    /** How many times the line broke during this update. */
    val drops: Int,
    /** Seconds left at the smoothed speed, null while there is too little to tell. */
    val etaSeconds: Long?,
)

/** How the line behaves, for a visual to say so rather than show a bare number. */
enum class LinkQuality {
    /** Fast and steady. */
    Good,

    /** Steady but slow. The update just takes its time. */
    Slow,

    /** It keeps breaking. The update resumes after every break. */
    Unstable,

    /** No network at all. The update waits for one. */
    Offline,
}

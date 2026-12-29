package dev.hivens.launch.api

/** What the one launch the launcher runs at a time is doing. */
sealed interface LaunchView {
    data object Idle : LaunchView

    /**
     * Getting ready, before any file is fetched. [stage] names the step in lower
     * case: `init`, `auth`, `sync`, `jvm`, `launch`. [progress] is a coarse share, 0 to 1.
     */
    data class Preparing(val stage: String, val progress: Float) : LaunchView

    data class Downloading(
        val file: Int,
        val files: Int,
        val downloadedBytes: Long,
        val totalBytes: Long,
        val bytesPerSecond: Long,
    ) : LaunchView

    data object Running : LaunchView

    /** The game was asked to end and has not gone yet. Nothing else may launch until it has. */
    data object Stopping : LaunchView

    /**
     * The launch failed. [code] says why in a word a widget can choose its own text
     * by: `exit-code`, `internal`, `content-changed`, `offline-no-client`,
     * `missing-auth-provider`, `no-such-provider`, `busy`, `no-natives`, `no-window`, or
     * another a newer build adds. [detail] is what goes with it, the exit code or the
     * message, where there is one.
     */
    data class Failed(val code: String, val detail: String? = null) : LaunchView
}

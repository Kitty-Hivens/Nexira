package dev.hivens.video.fetch.api

import java.nio.file.Path

/** Where an address that was asked for has got to. */
sealed interface VideoFetch {
    /** On its way. */
    sealed interface Running : VideoFetch {
        /** How far this step is, 0 to 1, or null where its size is not known. */
        val fraction: Float? get() = null
    }

    /** Asked for, and nothing has started. */
    data object Waiting : Running

    /** What fetches it is being fetched itself, which happens once. */
    data class InstallingTool(val doneBytes: Long = 0L, val totalBytes: Long = 0L) : Running {
        override val fraction: Float? get() = part(doneBytes, totalBytes)
    }

    /** The page is being read for the file on it. */
    data object ReadingPage : Running

    /** The file is on its way. [totalBytes] is 0 while the size is not known. */
    data class Downloading(val doneBytes: Long, val totalBytes: Long) : Running {
        override val fraction: Float? get() = part(doneBytes, totalBytes)
    }

    data class Ready(val file: Path) : VideoFetch

    /** Stopped by [VideoFetchKeys.Stop]. Asking again goes on from what is there. */
    data object Stopped : VideoFetch

    data class Failed(val cause: Throwable) : VideoFetch

    /** Nothing in this build fetches from there: a page of a video service on a phone. Its address still opens elsewhere. */
    data object Elsewhere : VideoFetch
}

private fun part(done: Long, total: Long): Float? = if (total > 0L) (done.toFloat() / total).coerceIn(0f, 1f) else null

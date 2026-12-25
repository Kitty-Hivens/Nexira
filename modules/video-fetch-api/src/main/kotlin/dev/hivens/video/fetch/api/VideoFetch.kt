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

    /**
     * There, in [quality] where its place offers several. [next] is another quality on its way, which takes the place of this
     * one once it is there. Until then, and where it does not come, this one stays.
     */
    data class Ready(val file: Path, val quality: Int? = null, val next: Running? = null) : VideoFetch

    /** Stopped by [VideoFetchKeys.Stop]. Asking again goes on from what is there. */
    data object Stopped : VideoFetch

    data class Failed(val cause: Throwable) : VideoFetch

    /** Nothing in this build fetches from there: a page of a video service on a phone. Its address still opens elsewhere. */
    data object Elsewhere : VideoFetch
}

/**
 * What the place a video comes from says of it, each null where it says nothing. [qualities] are the ones it can be had in,
 * the best first, by the name video services give them: 1080 for 1080p. None where it is one file.
 */
data class VideoAbout(val title: String? = null, val by: String? = null, val pictureUrl: String? = null, val qualities: List<Int> = emptyList())

/** The video at [url] in [quality], one of [VideoAbout.qualities]. */
data class VideoQuality(val url: String, val quality: Int)

private fun part(done: Long, total: Long): Float? = if (total > 0L) (done.toFloat() / total).coerceIn(0f, 1f) else null

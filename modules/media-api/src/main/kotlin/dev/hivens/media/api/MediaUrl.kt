package dev.hivens.media.api

import dev.hivens.video.fetch.api.VideoAddress
import dev.hivens.video.fetch.api.videoAddress

/** True when [url] is a video file, by its extension, without query and fragment. */
fun isVideoUrl(url: String): Boolean = videoAddress(url) == VideoAddress.File

/** True when [url] is a video service page (YouTube, Vimeo and others). */
fun isVideoServiceUrl(url: String): Boolean = videoAddress(url) == VideoAddress.Page

/** [isVideoUrl] or [isVideoServiceUrl]. */
fun isPlayableVideoUrl(url: String): Boolean = videoAddress(url) != null

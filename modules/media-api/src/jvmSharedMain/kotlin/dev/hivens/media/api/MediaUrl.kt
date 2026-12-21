package dev.hivens.media.api

import java.net.URI
import java.util.Locale

// Video containers the player's natives read. GIF, APNG and WebP stay with the image path. Judged by extension because
// the decision is made before any bytes are fetched.
private val VIDEO_EXTENSIONS = setOf(
    "mp4", "m4v", "mov", "webm", "mkv", "ogv", "avi", "mpg", "mpeg",
    "ts", "m2ts", "mts", "wmv", "asf", "flv", "3gp", "vob", "y4m",
)

// Service pages played through yt-dlp. Matched by host suffix, so subdomains count.
private val VIDEO_SERVICE_SUFFIXES = listOf("youtube.com", "youtu.be", "vimeo.com", "dailymotion.com")

/** True when [url] is a video file, by its extension, without query and fragment. */
fun isVideoUrl(url: String): Boolean {
    val path = url.substringBefore('?').substringBefore('#')
    val ext = path.substringAfterLast('.', "").lowercase(Locale.ROOT)
    return ext in VIDEO_EXTENSIONS
}

/** True when [url] is a video service page (YouTube, Vimeo and others) played through yt-dlp. */
fun isVideoServiceUrl(url: String): Boolean {
    val host = runCatching { URI(url).host }.getOrNull()?.lowercase(Locale.ROOT)?.removePrefix("www.") ?: return false
    return VIDEO_SERVICE_SUFFIXES.any { host == it || host.endsWith(".$it") }
}

/** [isVideoUrl] or [isVideoServiceUrl]. */
fun isPlayableVideoUrl(url: String): Boolean = isVideoUrl(url) || isVideoServiceUrl(url)

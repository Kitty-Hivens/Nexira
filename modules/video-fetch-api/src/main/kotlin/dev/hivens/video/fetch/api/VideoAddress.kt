package dev.hivens.video.fetch.api

import java.net.URI
import java.util.Locale

/** What the address of a video leads to. */
enum class VideoAddress {
    /** The video file itself. */
    File,

    /** A page of a video service, which the file has to be found on. */
    Page,
}

/** What [url] leads to, or null where it is no video. Told from the address alone, since nothing is fetched yet. */
fun videoAddress(url: String): VideoAddress? = when {
    extensionOf(url) in EXTENSIONS -> VideoAddress.File
    serviceOf(url) != null -> VideoAddress.Page
    else -> null
}

private fun extensionOf(url: String): String =
    url.substringBefore('?').substringBefore('#').substringAfterLast('.', "").lowercase(Locale.ROOT)

/** By the end of the host, so a subdomain counts. */
private fun serviceOf(url: String): String? {
    val host = runCatching { URI(url).host }.getOrNull()?.lowercase(Locale.ROOT) ?: return null
    return SERVICES.firstOrNull { host == it || host.endsWith(".$it") }
}

/** The containers skinema reads. A GIF, an APNG and a WebP are pictures. */
internal val EXTENSIONS = setOf(
    "mp4", "m4v", "mov", "webm", "mkv", "ogv", "avi", "mpg", "mpeg",
    "ts", "m2ts", "mts", "wmv", "asf", "flv", "3gp", "vob", "y4m",
)

private val SERVICES = listOf("youtube.com", "youtu.be", "vimeo.com", "dailymotion.com")

package dev.hivens.media.player

import androidx.compose.runtime.Composable
import dev.hivens.media.api.VideoShow
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.video.fetch.api.VideoAbout
import dev.hivens.video.fetch.api.VideoAddress
import dev.hivens.video.fetch.api.VideoFetchKeys
import dev.hivens.video.fetch.api.videoAddress
import java.net.URI
import java.net.URLDecoder

/** What a video is called, who it is by, and the address of its picture. */
internal data class Caption(val title: String, val by: String?, val picture: String?)

/**
 * What [show] is called: as whoever shows it says, else as its page does, else as the tags in its file do, and else by its
 * address.
 */
internal fun captionOf(show: VideoShow, about: VideoAbout?, tags: Map<String, String>): Caption {
    fun tag(name: String) = tags.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value?.takeIf(String::isNotBlank)
    return Caption(
        title = show.title ?: about?.title ?: tag("title") ?: nameIn(show.url),
        by = show.by ?: about?.by ?: tag("artist") ?: hostOf(show.url),
        picture = show.posterUrl ?: about?.pictureUrl,
    )
}

/** What the page of [url] says of its video, once it is known. */
@Composable
internal fun rememberAbout(url: String): VideoAbout? = rememberScopedSource(VideoFetchKeys.About).valueOrNull()?.get(url)

/** The name of the file, without its extension and as a person writes it, or the host of a page. */
private fun nameIn(url: String): String {
    if (videoAddress(url) == VideoAddress.Page) return hostOf(url) ?: url
    val file = url.substringBefore('?').substringBefore('#').substringAfterLast('/')
    return runCatching { URLDecoder.decode(file.replace("+", "%2B"), "UTF-8") }.getOrDefault(file).substringBeforeLast('.').replace('_', ' ').trim().ifEmpty { url }
}

private fun hostOf(url: String): String? = runCatching { URI(url).host }.getOrNull()?.removePrefix("www.")

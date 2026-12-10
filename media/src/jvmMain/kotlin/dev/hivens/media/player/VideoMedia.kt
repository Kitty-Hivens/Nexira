package dev.hivens.media.player

import dev.hivens.media.api.isVideoServiceUrl
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.theme.NxType
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.hivens.skinema.compose.VideoScale
import dev.hivens.i18n.api.Strings
import dev.hivens.media.MediaFetch
import dev.hivens.media.MediaResolver
import dev.hivens.i18n.api.strings
import dev.hivens.media.api.MediaApi
import dev.hivens.widget.api.SystemKeys
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.ui.nx.NxProgressBar
import dev.hivens.ui.press.clickable
import dev.hivens.ui.theme.NxMedia
import dev.hivens.ui.theme.NxShapes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.nio.file.Path

/** Resolution state of a remote video URL to a local cached file. */
sealed interface VideoLoad {

    /** Not playable yet: [fetch] is what that wait currently consists of. */
    data class Loading(val fetch: MediaFetch) : VideoLoad

    data class Ready(val path: Path) : VideoLoad

    data object Failed : VideoLoad

    /** The viewer stopped the fetch. Distinct from [Failed]: nothing went wrong. */
    data object Cancelled : VideoLoad
}

/**
 * A URL's resolution, plus the two things a viewer needs to do about it. Held
 * together because a progress readout with no way to stop the work is the state
 * this replaced.
 */
@Stable
class VideoResolution internal constructor(
    val load: VideoLoad,
    /** Stops the fetch. The state settles on [VideoLoad.Cancelled]. */
    val cancel: () -> Unit,
    /** Starts over after a failure or a cancellation. */
    val retry: () -> Unit,
)

/**
 * Resolves [url] to a local cached file, as observable state, through the resolver [sources] answers for it: a direct
 * video file through the cache, a service page (YouTube etc.) through the downloader. Either way the download lives in
 * the service scope, so leaving the composition cancels only the observation, and [cancel] is what stops the work itself.
 */
@Composable
internal fun rememberVideoResolution(url: String, sources: VideoSources): VideoResolution {
    val resolver: MediaResolver = remember(url, sources) { sources.resolverFor(url) }

    val fetch by resolver.fetchState(url).collectAsState()
    var attempt by remember(url) { mutableIntStateOf(0) }
    var outcome by remember(url) { mutableStateOf<VideoLoad?>(null) }

    LaunchedEffect(url, resolver, attempt) {
        outcome = null
        outcome = try {
            VideoLoad.Ready(resolver.resolve(url))
        } catch (e: CancellationException) {
            // Two different cancellations arrive here. This composition going
            // away must propagate, or the effect would report a state nobody is
            // watching. The fetch being stopped on purpose is a state to render.
            currentCoroutineContext().ensureActive()
            VideoLoad.Cancelled
        } catch (e: Exception) {
            VideoLoad.Failed
        }
    }

    // Until the resolve settles, the live fetch phase IS the state.
    val load = outcome ?: VideoLoad.Loading(fetch)
    return remember(load, resolver, url) {
        VideoResolution(load, cancel = { resolver.cancel(url) }, retry = { attempt++ })
    }
}

/**
 * A video by URL: shows [thumbUrl] (or a dark placeholder) while the file
 * resolves, naming what it is waiting on, measuring it where the size is
 * known, and offering to stop, then plays it with [VideoPlayer]. On failure it
 * offers a retry and the page in a browser. Skinema is local-only, so this
 * resolve step is unavoidable.
 *
 * [onCancelled] lets a caller that has somewhere to go back to (a poster, a
 * closing overlay) take it instead of showing the stopped state in place.
 */
@Composable
internal fun VideoMedia(
    url: String,
    thumbUrl: String? = null,
    modifier: Modifier = Modifier,
    autoPlay: Boolean = true,
    loop: Boolean = false,
    audio: Boolean = true,
    startMuted: Boolean = false,
    showControls: Boolean = true,
    scale: VideoScale = VideoScale.Fit,
    handoff: VideoHandoff? = null,
    onRequestFullscreen: (() -> Unit)? = null,
    onExitFullscreen: (() -> Unit)? = null,
    onCancelled: (() -> Unit)? = null,
) {
    val s = strings(MediaApi.ID)
    val browse = rememberScopedCommand(SystemKeys.OpenUrl)
    val sources = rememberScopedSource(VideoSourcesKey).valueOrNull() ?: run {
        PlaceholderBox(modifier, thumbUrl) {}
        return
    }
    val resolution = rememberVideoResolution(url, sources)
    when (val load = resolution.load) {
        is VideoLoad.Ready -> VideoPlayer(
            path                = load.path,
            modifier            = modifier,
            autoPlay            = autoPlay,
            loop                = loop,
            audio               = audio,
            startMuted          = startMuted,
            showControls        = showControls,
            scale               = scale,
            handoff             = handoff,
            onRequestFullscreen = onRequestFullscreen,
            onExitFullscreen    = onExitFullscreen,
        )
        // A caller that asked for no transport gets no fetch chrome either: an
        // ambient banner loops behind the page, and a progress readout with a
        // cancel over it is an interruption nobody asked for.
        is VideoLoad.Loading -> PlaceholderBox(modifier, thumbUrl) {
            if (showControls) FetchStatus(load.fetch, onCancel = resolution.cancel)
        }
        VideoLoad.Cancelled -> {
            if (onCancelled != null) LaunchedEffect(url) { onCancelled() }
            PlaceholderBox(modifier, thumbUrl) {
                if (showControls) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        NxText(s.text("videoCancelled"), color = NxMedia.ink.copy(alpha = 0.85f), style = NxType.bodySmall)
                        LinkText(s.text("videoRetry"), resolution.retry)
                    }
                }
            }
        }
        VideoLoad.Failed -> PlaceholderBox(modifier, thumbUrl) {
            if (showControls) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    NxText(s.text("videoError"), color = NxMedia.ink.copy(alpha = 0.85f), style = NxType.bodySmall)
                    LinkText(s.text("videoRetry"), resolution.retry)
                    if (browse != null) LinkText(s.text("videoOpenInBrowser")) { browse(url) }
                }
            }
        }
    }
}

/**
 * What the wait consists of: the phase in words, a measure where the size is
 * known (an indeterminate sweep where it is not), the byte counters once they
 * exist, and the way out.
 */
@Composable
internal fun FetchStatus(fetch: MediaFetch, onCancel: () -> Unit) {
    val s = strings(MediaApi.ID)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        NxText(
            text  = fetchLabel(fetch, s),
            color = NxMedia.ink.copy(alpha = 0.85f),
            style = NxType.bodySmall,
        )
        NxProgressBar(
            progress   = fetch.fraction,
            modifier   = Modifier.width(180.dp),
            trackColor = NxMedia.ink.copy(alpha = 0.25f),
        )
        byteLabel(fetch, s)?.let {
            NxText(
                text  = it,
                color = NxMedia.ink.copy(alpha = 0.6f),
                style = NxType.labelSmall,
            )
        }
        LinkText(s.text("videoCancelDownload"), onCancel)
    }
}

/**
 * Words that act on a click, over a video.
 *
 * Clipped and inset, so what answers the pointer is a rounded plate behind the words.
 * A control's own answer taken straight on the glyph bounds drew a rectangle the size
 * of the words, which reads as a selection and not as a link.
 */
@Composable
private fun LinkText(label: String, onClick: () -> Unit) {
    NxText(
        text     = label,
        color    = NxMedia.ink,
        style    = NxType.labelMedium.copy(textDecoration = TextDecoration.Underline),
        modifier = Modifier
            .clip(NxShapes.control)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
    )
}

private fun fetchLabel(fetch: MediaFetch, s: Strings): String = when (fetch) {
    // Idle here means the resolve has not reached the service yet. From the
    // outside that is still the generic wait.
    MediaFetch.Idle              -> s.text("videoLoading")
    is MediaFetch.InstallingTool -> s.text("videoFetchingTool")
    MediaFetch.Resolving         -> s.text("videoResolvingPage")
    is MediaFetch.Downloading    -> s.text("videoDownloading")
}

/** "12.4 MB / 45.6 MB", or just what has arrived while the size is unknown. */
private fun byteLabel(fetch: MediaFetch, s: Strings): String? {
    val (done, total) = when (fetch) {
        is MediaFetch.Downloading    -> fetch.doneBytes to fetch.totalBytes
        is MediaFetch.InstallingTool -> fetch.doneBytes to fetch.totalBytes
        else                         -> return null
    }
    if (done <= 0L) return null
    return if (total > 0L) "${sizeOf(done, s)} / ${sizeOf(total, s)}" else sizeOf(done, s)
}

/**
 * A byte count as a person reads it, in this module's words: binary units, one decimal, the unit that keeps the number
 * under four digits, and bytes below a kilobyte as bytes. The decimal mark is the language's, not the machine's.
 */
internal fun sizeOf(bytes: Long, s: Strings): String {
    val units = BYTE_UNITS.map { s.text(it) }
    if (bytes < 1024) return "$bytes ${units.first()}"
    var value = bytes.toDouble() / 1024.0
    var unit = 1
    while (value >= 1024.0 && unit < units.lastIndex) {
        value /= 1024.0
        unit++
    }
    return String.format(s.locale, "%.1f %s", value, units[unit])
}

private val BYTE_UNITS = listOf("byteUnitBytes", "byteUnitKilo", "byteUnitMega", "byteUnitGiga", "byteUnitTera")

@Composable
private fun PlaceholderBox(modifier: Modifier, thumbUrl: String?, overlay: @Composable () -> Unit) {
    Box(modifier.background(Color.Black.copy(alpha = 0.45f)), contentAlignment = Alignment.Center) {
        if (thumbUrl != null) {
            AsyncImage(
                model              = thumbUrl,
                contentDescription = null,
                contentScale       = ContentScale.Crop,
                modifier           = Modifier.fillMaxSize(),
            )
        }
        overlay()
    }
}

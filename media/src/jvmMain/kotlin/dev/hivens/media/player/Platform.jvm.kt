package dev.hivens.media.player

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.hivens.skinema.compose.VideoScale
import dev.hivens.core.net.TransferEngine
import dev.hivens.media.VideoCacheService
import dev.hivens.media.YtDlpService
import dev.hivens.media.api.MediaKeys
import dev.hivens.media.api.VideoEmbed
import dev.hivens.media.api.VideoShow
import dev.hivens.media.api.isPlayableVideoUrl
import dev.hivens.media.api.isVideoServiceUrl
import dev.hivens.media.player.generated.MediaWidgetRegistry
import dev.hivens.widget.api.WidgetRegistry
import dev.hivens.widget.api.rememberScopedCommand
import dev.hivens.widget.api.rememberScopedSource
import dev.hivens.widget.api.valueOrNull
import kotlinx.coroutines.CoroutineScope
import java.nio.file.Path

internal actual val mediaWidgets: WidgetRegistry = MediaWidgetRegistry

// A direct file goes through the cache, a service's page through the downloader, both into the same cache folder,
// over the public channel: what is played comes from public CDNs and the services, never through SmartyCraft.
internal actual fun videoSources(dataDir: Path, transfers: TransferEngine, scope: CoroutineScope): VideoSources {
    val cache by lazy { VideoCacheService(dir = dataDir.resolve("video-cache"), transfers = transfers, scope = scope) }
    val downloader by lazy {
        YtDlpService(toolsDir = dataDir.resolve("tools"), videoCacheDir = dataDir.resolve("video-cache"), transfers = transfers, scope = scope)
    }
    return VideoSources(resolve = { url -> if (isVideoServiceUrl(url)) downloader else cache }, closeScope = scope)
}

@Composable
internal actual fun WindowVideo(show: VideoShow, onDismiss: () -> Unit) {
    val handoff = rememberScopedSource(HandoffsKey).valueOrNull()?.find(show.url)
    FullscreenVideoWithHandoff(url = show.url, posterUrl = show.posterUrl, handoff = handoff, onDismiss = onDismiss)
}

@Composable
internal actual fun VideoInPlace(embed: VideoEmbed, modifier: Modifier) {
    val url = embed.url.trim()
    if (url.isBlank() || !isPlayableVideoUrl(url)) return
    // While the window shows the same video, the one in place steps aside, so only one decode runs.
    if (rememberScopedSource(MediaKeys.Shown).valueOrNull()?.url == url) return
    val showOverWindow = rememberScopedCommand(MediaKeys.ShowVideo)
    // Only a player with controls hands its place over: a silent loop's muted start is no viewing to carry on.
    val handoff = if (embed.controls) rememberScopedSource(HandoffsKey).valueOrNull()?.of(url) else null
    VideoMedia(
        url                 = url,
        thumbUrl            = embed.posterUrl,
        modifier            = modifier,
        autoPlay            = embed.autoPlay,
        loop                = embed.loop,
        audio               = embed.sound,
        startMuted          = !embed.sound,
        showControls        = embed.controls,
        scale               = if (embed.fill) VideoScale.Cover else VideoScale.Fit,
        handoff             = handoff,
        onRequestFullscreen = if (embed.controls) showOverWindow?.let { show -> { show(VideoShow(url, embed.posterUrl)) } } else null,
    )
}

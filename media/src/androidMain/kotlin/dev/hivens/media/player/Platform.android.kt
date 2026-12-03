package dev.hivens.media.player

import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import dev.hivens.core.net.TransferEngine
import dev.hivens.media.VideoCacheService
import dev.hivens.media.api.VideoEmbed
import dev.hivens.media.api.VideoShow
import dev.hivens.media.player.generated.MediaWidgetRegistry
import dev.hivens.widget.api.WidgetRegistry
import kotlinx.coroutines.CoroutineScope
import java.nio.file.Path

internal actual val mediaWidgets: WidgetRegistry = MediaWidgetRegistry

// A phone plays nothing itself yet, so nothing is fetched to play: the cache is there for the day it does.
internal actual fun videoSources(dataDir: Path, transfers: TransferEngine, scope: CoroutineScope): VideoSources {
    val cache by lazy { VideoCacheService(dir = dataDir.resolve("video-cache"), transfers = transfers, scope = scope) }
    return VideoSources(resolve = { cache }, closeScope = scope)
}

// The link goes to the app the person watches video in, and the window's video closes at once: nothing is left to
// show here. An in-app player for direct video files comes with the Android player.
@Composable
internal actual fun WindowVideo(show: VideoShow, onDismiss: () -> Unit) {
    val context = LocalContext.current
    LaunchedEffect(show) {
        val _ = runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(show.url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        onDismiss()
    }
}

// No moving picture in place on a phone yet: what lies under it stays.
@Composable
internal actual fun VideoInPlace(embed: VideoEmbed, modifier: Modifier) = Unit

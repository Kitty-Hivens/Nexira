package dev.hivens.media.player

import dev.hivens.ui.nx.NxText
import dev.hivens.ui.theme.NxShapes
import dev.hivens.ui.theme.NxType
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.hivens.skinema.compose.VideoScale
import dev.hivens.i18n.api.strings
import dev.hivens.media.api.MediaApi
import dev.hivens.media.api.MediaKeys
import dev.hivens.media.api.VideoShow
import dev.hivens.media.api.isPlayableVideoUrl
import dev.hivens.widget.api.rememberScopedCommand
import dev.hivens.widget.api.rememberScopedSource
import dev.hivens.widget.api.valueOrNull
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.icons.Symbol
import dev.hivens.ui.press.clickable
import dev.hivens.widget.api.rememberProps
import dev.hivens.widget.model.PropLabel
import dev.hivens.widget.model.Widget
import dev.hivens.widget.model.WidgetInstance
import kotlinx.serialization.Serializable
import dev.hivens.ui.theme.NxInk

@Serializable
data class VideoPlayerProps(
    @PropLabel("widget.home.new.video.url") val videoUrl: String = "",
)

/**
 * A small inline video player for the layout: paste a video URL (direct file or
 * a YouTube/Vimeo page) and it plays in place, with an expand button that opens
 * the same video over the window. Play is click-gated so a placed widget does not
 * download on mount, and the inline player is dropped while the window shows the
 * same video so only one decode runs at a time.
 */
@Widget(id = "home.new.video", displayName = "widget.home.new.video", propsClass = VideoPlayerProps::class)
@Composable
fun VideoPlayerWidget(instance: WidgetInstance) {
    val p = instance.rememberProps<VideoPlayerProps>()
    val s = strings(MediaApi.ID)
    val url = p.videoUrl.trim()

    var playing by remember(url) { mutableStateOf(false) }
    val showOverWindow = rememberScopedCommand(MediaKeys.ShowVideo)
    val expanded = rememberScopedSource(MediaKeys.Shown).valueOrNull()?.url == url
    // Kept by the module per address, so the inline player and the one over the
    // window are two views of one viewing rather than two separate starts.
    val handoff = rememberScopedSource(HandoffsKey).valueOrNull()?.of(url)

    // The inline player leaves the composition while the fullscreen one plays, and
    // its fullscreen button with it, so the keyboard cannot find its way back on its
    // own: closing the fullscreen player sent it to the first control of the page. It
    // is handed to the inline player once that is drawn again, if it was there when
    // the fullscreen one opened.
    val inlineFocus = remember { FocusRequester() }
    val focusInside = remember { FocusInside() }
    var focusBack by remember(url) { mutableStateOf(false) }
    LaunchedEffect(expanded, focusBack) {
        if (expanded || !focusBack) return@LaunchedEffect
        // The cached file is resolved again before the inline player draws, a frame
        // or a few after the fullscreen one went.
        repeat(FOCUS_BACK_FRAMES) {
            withFrameNanos { }
            if (inlineFocus.requestFocus(FocusDirection.Enter)) {
                focusBack = false
                return@LaunchedEffect
            }
        }
        focusBack = false
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clip(NxShapes.card)
            .background(Color.Black)
            .onFocusChanged { focusInside.value = it.hasFocus },
        contentAlignment = Alignment.Center,
    ) {
        when {
            url.isBlank() || !isPlayableVideoUrl(url) -> EmptyState(s.text("videoWidgetEmpty"))
            // While expanded, drop the inline player so only the fullscreen one decodes.
            playing && !expanded -> VideoMedia(
                url                 = url,
                modifier            = Modifier.fillMaxSize().focusRequester(inlineFocus),
                autoPlay            = true,
                loop                = false,
                audio               = true,
                showControls        = true,
                scale               = VideoScale.Fit,
                handoff             = handoff,
                onRequestFullscreen = showOverWindow?.let { show ->
                    {
                        focusBack = focusInside.value
                        show(VideoShow(url))
                    }
                },
                // Stopping the download drops back to the poster, which is where
                // pressing play again starts from.
                onCancelled         = { playing = false },
            )
            else -> PlayPoster(onClick = { playing = true })
        }
    }
}

/** Whether the keyboard focus is in the widget, as its last focus event said. */
private class FocusInside {
    var value = false
}

/** How many frames the inline player gets to come back before the focus stops waiting for it. */
private const val FOCUS_BACK_FRAMES = 30

@Composable
private fun PlayPoster(onClick: () -> Unit) {
    Box(
        modifier = Modifier.size(56.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.5f)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Symbol(NxIcon.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(32.dp))
    }
}

@Composable
private fun EmptyState(hint: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Symbol(NxIcon.PlayArrow, contentDescription = null, tint = NxInk.quiet.copy(alpha = 0.6f), modifier = Modifier.size(32.dp))
        NxText(
            text     = hint,
            style    = NxType.bodySmall,
            color    = NxInk.quiet,
            modifier = Modifier.padding(horizontal = 12.dp),
        )
    }
}

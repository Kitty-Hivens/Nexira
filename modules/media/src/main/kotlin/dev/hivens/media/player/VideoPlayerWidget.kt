package dev.hivens.media.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.hivens.i18n.api.strings
import dev.hivens.media.api.MediaApi
import dev.hivens.media.api.VideoShow
import dev.hivens.media.api.isPlayableVideoUrl
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.icons.Symbol
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.theme.NxMedia
import dev.hivens.ui.theme.NxShapes
import dev.hivens.ui.theme.NxType
import dev.hivens.widget.api.rememberProps
import dev.hivens.widget.model.PropLabel
import dev.hivens.widget.model.Widget
import dev.hivens.widget.model.WidgetInstance
import kotlinx.serialization.Serializable

@Serializable
data class VideoPlayerProps(
    @PropLabel("widget.home.new.video.url") val videoUrl: String = "",
)

/** A small player for the layout: a video by the address the person set. It fetches nothing until it is started, and stays a player on the way back to its page. */
@Widget(id = "home.new.video", displayName = "widget.home.new.video", propsClass = VideoPlayerProps::class)
@Composable
fun VideoPlayerWidget(instance: WidgetInstance) {
    val url = instance.rememberProps<VideoPlayerProps>().videoUrl.trim()
    var started by rememberSaveable(url) { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(NxShapes.card).background(Color.Black), contentAlignment = Alignment.Center) {
        when {
            !isPlayableVideoUrl(url) -> Unset()
            // A fetch that was stopped leads back to the sign it was started by.
            started -> PagePlayer(Showing(VideoShow(url)), Modifier.fillMaxSize(), onStopped = { started = false })
            else -> Glyph(NxIcon.PlayArrow, strings(MediaApi.ID).text("audioPlay"), 36.dp) { started = true }
        }
    }
}

@Composable
private fun Unset() = Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Symbol(NxIcon.PlayArrow, contentDescription = null, tint = NxMedia.quiet, modifier = Modifier.size(32.dp))
    NxText(strings(MediaApi.ID).text("videoWidgetEmpty"), style = NxType.bodySmall, color = NxMedia.quiet, modifier = Modifier.padding(horizontal = 12.dp))
}

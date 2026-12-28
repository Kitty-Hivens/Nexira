package dev.hivens.media.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.hivens.i18n.api.strings
import dev.hivens.media.api.MediaApi
import dev.hivens.playback.api.PlaybackSource
import dev.hivens.playback.api.PlaybackState
import dev.hivens.raster.api.RasterSize
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.theme.NxMedia
import dev.hivens.ui.theme.NxType
import dev.hivens.video.api.Video
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.nio.file.Files
import kotlin.math.roundToInt

/**
 * What the video is and how it is shown, for whoever wonders why it looks as it does: the size it has and the one it is drawn
 * at in [room], what decodes it, how it is drawn where that is a choice, and the file it plays from.
 */
@Composable
internal fun Facts(size: RasterSize?, room: IntSize, settings: Settings, state: PlaybackState, sound: Sound, video: Video, modifier: Modifier) {
    val s = strings(MediaApi.ID)
    val position by rememberPosition(state)
    // Known once a picture is decoded and drawn, and both may fall back later.
    val (onGpu, quick) = produceState(false to false, video) {
        while (true) {
            value = video.hardware to video.quick
            delay(LOOK_MS)
        }
    }.value
    val file = (state.source as PlaybackSource.File).path
    val bytes by produceState<Long?>(null, file) { value = withContext(Dispatchers.IO) { runCatching { Files.size(file) }.getOrNull() } }
    Column(
        modifier.background(NxMedia.scrim.copy(alpha = 0.72f), RoundedCornerShape(6.dp)).padding(horizontal = 14.dp, vertical = 10.dp).widthIn(max = 420.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        if (size != null) {
            Fact(s.text("videoFactPicture"), "${size.width}\u00D7${size.height}")
            Fact(s.text("videoFactDrawn"), drawnIn(size, room).let { "${it.width}\u00D7${it.height}" })
        }
        if (settings.quality != null) Fact(s.text("videoQuality"), listOfNotNull(settings.quality, settings.qualities.firstOrNull()).distinct().joinToString(" / ", transform = ::qualityName))
        Fact(s.text("videoFactDecoder"), s.text(if (onGpu) "videoFactHardware" else "videoFactSoftware"))
        if (settings.setQuick != null) Fact(s.text("videoFactDrawing"), s.text(if (quick) "videoFactQuick" else "videoFactOrdinary"))
        Fact(s.text("videoFactFile"), listOfNotNull(file.fileName.toString().substringAfterLast('.', "").uppercase().ifEmpty { null }, bytes?.let { sizeOf(it, s) }).joinToString(" "))
        Fact(s.text("videoSpeed"), rateName(state.playhead.rate))
        Fact(s.text("videoVolume"), "${(sound.heard * 100).roundToInt()}%")
        Fact(s.text("videoFactPosition"), "%d.%03d".format(position / 1000, position % 1000))
    }
}

@Composable
private fun Fact(name: String, said: String) = Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    NxText(name, Modifier.widthIn(min = 120.dp), color = NxMedia.ink.copy(alpha = 0.6f), style = NxType.labelSmall, maxLines = 1)
    NxText(said, color = NxMedia.ink, style = NxType.labelSmall.copy(fontFeatureSettings = "tnum"), maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** [size] made as large as it goes into [room] whole. */
internal fun drawnIn(size: RasterSize, room: IntSize): IntSize {
    val scale = minOf(room.width.toFloat() / size.width, room.height.toFloat() / size.height)
    return IntSize((size.width * scale).roundToInt(), (size.height * scale).roundToInt())
}

private const val LOOK_MS = 1_000L

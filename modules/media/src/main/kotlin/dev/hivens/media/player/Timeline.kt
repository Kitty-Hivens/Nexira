package dev.hivens.media.player

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import dev.hivens.i18n.api.strings
import dev.hivens.media.api.MediaApi
import dev.hivens.playback.api.PlaybackState
import dev.hivens.raster.api.RasterSize
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxMedia
import dev.hivens.ui.theme.NxShapes
import dev.hivens.ui.theme.NxType
import dev.hivens.video.api.Video
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * Where the video is and the way to anywhere in it: a press goes there, a drag takes the picture along, and over the pointer
 * stands the picture of that place, or its time alone without [previews]. The line is lighter as far as the video has
 * [loaded]. With no [state] there is nothing to go through yet.
 */
@Composable
internal fun Timeline(
    state: PlaybackState?,
    loaded: Float,
    video: Video?,
    previews: Previews?,
    thumbAtRest: Boolean,
    onSeek: (Long) -> Unit,
    onDragged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val length = state?.durationMs?.takeIf { it > 0L && !state.live }
    val position = if (state == null) 0L else rememberPosition(state).value
    var pointed by remember { mutableStateOf<Float?>(null) }
    Box(modifier.fillMaxWidth()) {
        Track(
            fraction = { if (length == null) 0f else (position.toFloat() / length).coerceIn(0f, 1f) },
            name = strings(MediaApi.ID).text("videoTimeline"),
            enabled = length != null,
            thumbAtRest = thumbAtRest,
            loaded = loaded,
            onMove = { if (length != null) onSeek((it * length).toLong()) },
            onDragged = onDragged,
            onPointed = { pointed = it },
        )
        val at = pointed
        if (at != null && length != null) {
            val size = video?.size?.collectAsState()?.value
            Preview((at * length).toLong(), length, previews, size, Modifier.align(Alignment.TopStart).above(at))
        }
    }
}

/** The picture at [positionMs] with its time, or the time alone where there is no picture of it. */
@Composable
private fun Preview(positionMs: Long, durationMs: Long, previews: Previews?, video: RasterSize?, modifier: Modifier) {
    var picture by remember { mutableStateOf<ImageBitmap?>(null) }
    val step = previews?.stepOf(positionMs, durationMs)
    LaunchedEffect(previews, step) {
        if (previews == null || step == null) return@LaunchedEffect
        // A pointer on its way across asks for nothing.
        if (previews.known(step) == null) delay(ASKED_AFTER_MS)
        previews.at(step)?.let { picture = it }
    }
    Column(modifier.padding(bottom = 6.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        picture?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(previewSize(video)).clip(NxShapes.tooltip)) }
        NxText(
            timeOf(positionMs),
            modifier = Modifier.clip(NxShapes.tooltip).background(NxMedia.scrim.copy(alpha = 0.6f)).padding(horizontal = 6.dp, vertical = 2.dp),
            color = NxMedia.ink,
            style = NxType.labelMedium.copy(fontFeatureSettings = "tnum"),
        )
    }
}

/** As wide as [WIDEST] and as tall as its half and more, in the shape of the video. */
internal fun previewSize(video: RasterSize?): DpSize {
    val shape = if (video == null) 16f / 9f else video.width.toFloat() / video.height
    return if (shape >= WIDEST / TALLEST) DpSize(WIDEST.dp, (WIDEST / shape).dp) else DpSize((TALLEST * shape).dp, TALLEST.dp)
}

/** Over the top edge of the parent, its middle at [fraction] of the width and none of it outside. */
private fun Modifier.above(fraction: Float): Modifier = layout { measurable, constraints ->
    val content = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0, maxHeight = Constraints.Infinity))
    val width = constraints.maxWidth
    layout(0, 0) {
        content.place(((fraction * width).roundToInt() - content.width / 2).coerceIn(0, maxOf(0, width - content.width)), -content.height)
    }
}

/**
 * A thin line with its measure and a round thumb, over a picture. [onMove] is told of the press and of every move under it,
 * [onDragged] of the hold, [onPointed] of where the pointer is over it and null once it has left.
 */
@Composable
internal fun Track(
    fraction: () -> Float,
    name: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    thumbAtRest: Boolean = true,
    loaded: Float = 0f,
    onMove: (Float) -> Unit,
    onDragged: (Boolean) -> Unit = {},
    onPointed: (Float?) -> Unit = {},
) {
    // The gestures live as long as the track, and what is handed in is made anew with every state.
    val move by rememberUpdatedState(onMove)
    val dragged by rememberUpdatedState(onDragged)
    val point by rememberUpdatedState(onPointed)
    val shown by rememberUpdatedState(fraction)
    var pointer by remember { mutableStateOf<Float?>(null) }
    var held by remember { mutableStateOf(false) }
    val ink = NxMedia.ink
    val played = seen(NxColor.lead(), ink)
    val active = enabled && (held || pointer != null)
    Box(
        modifier
            .fillMaxWidth()
            .height(24.dp)
            // A control of its own, or its name would be read as the picture's.
            .semantics(mergeDescendants = true) {
                contentDescription = name
                progressBarRangeInfo = ProgressBarRangeInfo(shown(), 0f..1f)
                if (enabled) setProgress { move(it.coerceIn(0f, 1f)); true }
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.first()
                        val left = event.type == PointerEventType.Exit || (event.type == PointerEventType.Release && change.type == PointerType.Touch)
                        pointer = if (left) null else (change.position.x / size.width).coerceIn(0f, 1f)
                        point(pointer)
                    }
                }
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    // Taken, or the press would pause the video under it.
                    down.consume()
                    held = true
                    dragged(true)
                    try {
                        move((down.position.x / size.width).coerceIn(0f, 1f))
                        val _ = drag(down.id) {
                            move((it.position.x / size.width).coerceIn(0f, 1f))
                            it.consume()
                        }
                    } finally {
                        held = false
                        dragged(false)
                    }
                }
            }
            .drawBehind {
                val at = shown().coerceIn(0f, 1f) * size.width
                val line = (if (active) 4.dp else 2.dp).toPx()
                fun line(to: Float, colour: Color) = drawRoundRect(
                    colour, Offset(0f, center.y - line / 2), Size(to, line), CornerRadius(line / 2),
                )
                line(size.width, ink.copy(alpha = 0.3f))
                if (loaded > 0f) line(loaded.coerceAtMost(1f) * size.width, ink.copy(alpha = 0.12f))
                if (active) line((pointer ?: 0f) * size.width, ink.copy(alpha = 0.3f))
                line(at, played)
                if (active || thumbAtRest) drawCircle(played, (if (held) 7.dp else 6.dp).toPx(), Offset(at, center.y))
            },
    )
}

/** The look's own [colour], and as much nearer the [ink] as it takes to be seen on a dark shade. */
internal fun seen(colour: Color, ink: Color): Color {
    var part = 0f
    while (part < 1f && lerp(colour, ink, part).luminance() < SEEN) part += 0.1f
    return lerp(colour, ink, part)
}

private const val SEEN = 0.22f
private const val WIDEST = 176f
private const val TALLEST = 132f
private const val ASKED_AFTER_MS = 40L

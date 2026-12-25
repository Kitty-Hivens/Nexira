package dev.hivens.media.player

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.hivens.i18n.api.strings
import dev.hivens.media.api.MediaApi
import dev.hivens.playback.api.PlaybackPhase
import dev.hivens.playback.api.PlaybackState
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.nx.NxMenuAlign
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.theme.NxMedia
import dev.hivens.ui.theme.NxType
import dev.hivens.video.api.Video

/** What a video over the window can be told, each null where it cannot be told now. */
internal class Controls(
    val toggle: (() -> Unit)?,
    /** Puts an end to the fetch, in the place of [toggle] while there is nothing to play. */
    val stop: (() -> Unit)?,
    val seek: (Long) -> Unit,
    val skip: (Long) -> Unit,
    /** The video before this one and after it, where it stands among others. Null for one that stands alone. */
    val among: Among?,
    val full: FullControl?,
    val settings: Settings,
)

/** The way through the videos of a page, each end null where there is none further. */
internal class Among(val previous: (() -> Unit)?, val next: (() -> Unit)?)

/** The middles of the signs from their edge, the row from the foot, and the rest, as the bar is drawn. */
private val ROW = 85.dp
private val SIDE = 19.dp
private val SMALL = 34.dp
private val LARGE = 52.dp
private val THIN = 26.dp

/**
 * The foot of a video over the window: the timeline from edge to edge, and one row under it on one line. At the left the way
 * through the video, in the middle what it is, at the right how it sounds and stands. It is there while the video is still on
 * its way, with [state] null, [loaded] as far as it has come and [status] in place of who made it.
 *
 * Where the row has no room for the time between its signs, the time stands over the timeline, as on a page.
 *
 * It lies on a shade of its own, since the picture may be white there. [onHeld] is told while a hand is on it.
 */
@Composable
internal fun WindowBar(
    caption: Caption,
    state: PlaybackState?,
    loaded: Float,
    status: String?,
    video: Video?,
    previews: Previews?,
    controls: Controls,
    sound: Sound,
    changeSound: ChangeSound,
    onHeld: (Boolean) -> Unit,
) {
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    var dragged by remember { mutableStateOf(false) }
    var asked by remember { mutableStateOf(false) }
    val tell by rememberUpdatedState(onHeld)
    // A menu takes the pointer from the bar it hangs over.
    LaunchedEffect(hovered, dragged, asked) { tell(hovered || dragged || asked) }
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
        val wide = maxWidth
        val narrow = wide < 520.dp
        val leading = ROOM_LEADING + (if (narrow) 0.dp else GAP_LEADING) + BEFORE_TIME + widestTime(state)
        // Between the two groups, which it never pushes: it gives up its picture, and then all of itself.
        val room = wide - maxOf(SIDES, leading + AFTER_TIME) * 2
        val told = room >= 200.dp
        val inRow = told || leading + trailingRoom(controls, compact = wide < 640.dp) <= wide
        val over = if (inRow) 0.dp else TIME_OVER
        Shade(dark = 104.dp + over, fade = minOf(130.dp, maxHeight * 0.2f))
        if (state != null && !inRow) Time(state, Modifier.align(Alignment.BottomStart).padding(start = SIDE, bottom = ROW + 12.dp), strength = 0.9f)
        Box(Modifier.fillMaxWidth().height(ROW + 12.dp).hoverable(hover)) {
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(ROW)) {
                Leading(state, controls, compact = narrow, timed = inRow, Modifier.align(Alignment.CenterStart))
                val more: @Composable () -> Unit = { More(controls.settings, THIN, room = SIGN_TRAILING, align = if (told) NxMenuAlign.Start else NxMenuAlign.End) { asked = it } }
                if (told) About(caption, status, previews, state?.durationMs, pictured = room >= 340.dp, more, Modifier.align(Alignment.Center).widthIn(max = room))
                Trailing(controls, sound, changeSound, compact = wide < 640.dp, onDragged = { dragged = it }, more = more.takeUnless { told }, Modifier.align(Alignment.CenterEnd))
            }
            Timeline(state, loaded, video, previews, thumbAtRest = true, onSeek = controls.seek, onDragged = { dragged = it }, Modifier.align(Alignment.TopCenter).padding(horizontal = SIDE))
        }
    }
}

/** How much of the width each group keeps to itself beside the middle, and more of it where the time needs more. */
private val SIDES = 292.dp

/** What the signs at the left take from the edge on, the gap before the pause in a wide row, and the gaps round the time. */
private val ROOM_LEADING = 8.dp + 53.dp + 74.dp + 53.dp
private val GAP_LEADING = 10.dp
private val BEFORE_TIME = 14.dp
private val AFTER_TIME = 8.dp

/** The line of the time where it stands over the timeline. */
private val TIME_OVER = 16.dp

/** What [Trailing] takes with the dots in it and the volume folded. */
private fun trailingRoom(controls: Controls, compact: Boolean): Dp {
    val signs = 2 + listOf(controls.settings.setLoop != null && !compact, controls.full != null).count { it }
    return SIGN_TRAILING * signs + gapTrailing(compact) * (signs - 1) + END_TRAILING
}

private val SIGN_TRAILING = 52.dp
private val END_TRAILING = 21.dp
private fun gapTrailing(compact: Boolean): Dp = if (compact) 0.dp else 16.dp

@Composable
private fun Leading(state: PlaybackState?, controls: Controls, compact: Boolean, timed: Boolean, modifier: Modifier) {
    val s = strings(MediaApi.ID)
    val playing = state == null || state.phase == PlaybackPhase.Playing || state.phase == PlaybackPhase.Opening
    Row(modifier.padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        val among = controls.among
        if (among != null) Glyph(NxIcon.SkipPrevious, s.text("videoPrevious"), SMALL, onClick = among.previous)
        else Glyph(NxIcon.Replay10, s.text("videoSkipBack"), THIN, room = 53.dp, onClick = controls.toggle?.let { { controls.skip(-SKIP_MS) } })
        Spacer(Modifier.width(if (compact) 0.dp else GAP_LEADING))
        when {
            controls.toggle != null -> Glyph(
                if (playing) NxIcon.Pause else NxIcon.PlayArrow,
                s.text(if (playing) "audioPause" else if (state.phase == PlaybackPhase.Ended) "videoReplay" else "audioPlay"),
                LARGE, room = 74.dp, onClick = controls.toggle,
            )
            else -> Glyph(NxIcon.Stop, s.text("videoCancelDownload"), LARGE, room = 74.dp, onClick = controls.stop)
        }
        if (among != null) Glyph(NxIcon.SkipNext, s.text("videoNext"), SMALL, onClick = among.next)
        else Glyph(NxIcon.Forward10, s.text("videoSkipForward"), THIN, room = 53.dp, onClick = controls.toggle?.let { { controls.skip(SKIP_MS) } })
        if (state != null && timed) Time(state, Modifier.padding(start = BEFORE_TIME))
    }
}

/** The picture of the video, its name, who it is by or how far it has come, and [more] of it. */
@Composable
private fun About(caption: Caption, status: String?, previews: Previews?, durationMs: Long?, pictured: Boolean, more: @Composable () -> Unit, modifier: Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        if (pictured) Cover(caption.picture, previews, durationMs)
        Column(Modifier.weight(1f, fill = false)) {
            NxText(caption.title, color = NxMedia.ink, style = NxType.titleMedium.copy(fontSize = 16.sp, lineHeight = 19.sp, fontWeight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
            val second = status ?: caption.by
            if (second != null) NxText(second, color = NxMedia.ink.copy(alpha = 0.67f), style = NxType.bodyLarge.copy(fontSize = 16.sp, lineHeight = 19.sp, fontFeatureSettings = "tnum"), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        more()
    }
}

/** The picture it came with, and a frame of the video where it came with none. */
@Composable
private fun Cover(address: String?, previews: Previews?, durationMs: Long?) {
    val place = Modifier.size(100.dp, 56.dp).clip(RoundedCornerShape(2.dp)).background(NxMedia.ink.copy(alpha = 0.1f))
    if (address != null) return AsyncImage(address, contentDescription = null, contentScale = ContentScale.Crop, modifier = place)
    val frame by produceState<ImageBitmap?>(null, previews, durationMs) {
        // A little way in: a video often begins on black.
        if (previews != null && durationMs != null) value = previews.at(previews.stepOf(durationMs / 5, durationMs))
    }
    val shown = frame
    if (shown == null) Box(place) else Image(shown, contentDescription = null, contentScale = ContentScale.Crop, modifier = place)
}

@Composable
private fun Trailing(controls: Controls, sound: Sound, changeSound: ChangeSound, compact: Boolean, onDragged: (Boolean) -> Unit, more: (@Composable () -> Unit)?, modifier: Modifier) {
    val s = strings(MediaApi.ID)
    val settings = controls.settings
    Row(modifier.padding(end = END_TRAILING), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(gapTrailing(compact))) {
        Volume(sound, changeSound, onDragged, room = SIGN_TRAILING)
        if (settings.setLoop != null && !compact) {
            Glyph(NxIcon.Repeat, s.text("videoRepeat"), THIN, room = SIGN_TRAILING, strength = if (settings.loop) 1f else QUIET, line = true) { settings.setLoop(!settings.loop) }
        }
        more?.invoke()
        controls.full?.let { FullGlyph(it, THIN, room = SIGN_TRAILING) }
    }
}

@Composable
internal fun Time(state: PlaybackState, modifier: Modifier = Modifier, strength: Float = QUIET) {
    val position by rememberPosition(state)
    val length = state.durationMs
    NxText(
        if (length == null) timeOf(position) else "${timeOf(position)} / ${timeOf(length)}",
        modifier = modifier,
        color = NxMedia.ink.copy(alpha = strength),
        style = timeStyle(),
        maxLines = 1,
    )
}

/** Digits of one width, or the text shivers as it counts. */
@Composable
private fun timeStyle(): TextStyle = NxType.bodySmall.copy(fontSize = 12.sp, fontWeight = FontWeight.Normal, fontFeatureSettings = "tnum")

/** How wide [Time] gets before the end of [state], and what it takes with hours while the length is not known. */
@Composable
private fun widestTime(state: PlaybackState?): Dp {
    if (state == null) return 0.dp
    val text = state.durationMs?.let { "${timeOf(it)} / ${timeOf(it)}" } ?: "0:00:00"
    val width = rememberTextMeasurer().measure(text, timeStyle(), maxLines = 1, softWrap = false).size.width
    return with(LocalDensity.current) { width.toDp() }
}

/** What stands back beside the signs that are on. */
internal const val QUIET = 0.55f

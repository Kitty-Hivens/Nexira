package dev.hivens.media.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.hivens.i18n.api.strings
import dev.hivens.media.api.MediaApi
import dev.hivens.playback.api.PlaybackPhase
import dev.hivens.playback.api.PlaybackState
import dev.hivens.ui.icons.IconKey
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.icons.Symbol
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.press.clickable
import dev.hivens.ui.theme.Motion
import dev.hivens.ui.theme.NxMedia
import dev.hivens.ui.theme.NxType
import dev.hivens.video.api.Video

/** The sizes of the bar in each place. */
private class Measures(val dark: Dp, val fade: Dp, val side: Dp, val glyph: Dp, val play: Dp, val row: Dp, val foot: Dp)

private fun measuresOf(place: Place): Measures = when (place) {
    Place.Page -> Measures(dark = 60.dp, fade = 52.dp, side = 10.dp, glyph = 18.dp, play = 22.dp, row = 34.dp, foot = 4.dp)
    Place.Window -> Measures(dark = 110.dp, fade = 130.dp, side = 19.dp, glyph = 22.dp, play = 30.dp, row = 48.dp, foot = 19.dp)
}

/**
 * The foot of a player: a shade of its own under it, since the picture may be white there, the timeline over the whole
 * width, and one row of plain signs. Without [sound] the video has none to set. [onHeld] is told while a hand is on it.
 */
@Composable
internal fun ControlBar(
    place: Place,
    state: PlaybackState,
    drive: Drive,
    video: Video,
    previews: Previews,
    sound: Sound?,
    changeSound: ChangeSound,
    full: FullControl?,
    onHeld: (Boolean) -> Unit,
) {
    val s = strings(MediaApi.ID)
    val m = measuresOf(place)
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    var dragged by remember { mutableStateOf(false) }
    val tell by rememberUpdatedState(onHeld)
    LaunchedEffect(hovered, dragged) { tell(hovered || dragged) }
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
        // A low picture is not covered by it to the half.
        Shade(m.dark, minOf(m.fade, maxHeight * 0.2f))
        Column(Modifier.fillMaxWidth().hoverable(hover).padding(start = m.side, end = m.side, bottom = m.foot)) {
            Timeline(place, state, video, previews, onSeek = drive::seek, onDragged = { dragged = it })
            Row(Modifier.fillMaxWidth().height(m.row), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (place == Place.Window) 4.dp else 0.dp)) {
                val playing = state.phase == PlaybackPhase.Playing || state.phase == PlaybackPhase.Opening
                Glyph(
                    if (playing) NxIcon.Pause else NxIcon.PlayArrow,
                    s.text(if (playing) "audioPause" else if (state.phase == PlaybackPhase.Ended) "videoReplay" else "audioPlay"),
                    m.play, onClick = drive::toggle,
                )
                if (place == Place.Window) {
                    Glyph(NxIcon.Replay10, s.text("videoSkipBack"), m.glyph) { drive.skip(-SKIP_MS) }
                    Glyph(NxIcon.Forward10, s.text("videoSkipForward"), m.glyph) { drive.skip(SKIP_MS) }
                }
                Time(state, Modifier.padding(start = 6.dp))
                Spacer(Modifier.weight(1f))
                if (sound != null) Volume(sound, changeSound, m.glyph, onDragged = { dragged = it })
                if (full != null) {
                    Glyph(
                        if (full.on) NxIcon.CloseFullscreen else NxIcon.OpenInFull,
                        s.text(if (full.on) "videoExitFullscreen" else "videoFullscreen"),
                        m.glyph, onClick = full.turn,
                    )
                }
            }
        }
    }
}

/**
 * Dark enough for white signs on a white picture over the [dark] foot, where they stand, and gone over the [fade] above it,
 * slower towards its top, so there is no line where it begins.
 */
@Composable
private fun Shade(dark: Dp, fade: Dp) {
    val scrim = NxMedia.scrim
    val whole = dark + fade
    val stops = remember(scrim, dark, fade) {
        Array(FADE_STOPS + 2) { i ->
            val part = i / FADE_STOPS.toFloat()
            if (i <= FADE_STOPS) fade / whole * part to scrim.copy(alpha = SHADE_AT_EDGE * part * part * (3 - 2 * part)) else 1f to scrim.copy(alpha = SHADE_AT_FOOT)
        }
    }
    Box(Modifier.fillMaxWidth().height(whole).background(Brush.verticalGradient(*stops)))
}

private const val FADE_STOPS = 8
private const val SHADE_AT_EDGE = 0.5f
private const val SHADE_AT_FOOT = 0.78f

@Composable
private fun Time(state: PlaybackState, modifier: Modifier) {
    val position by rememberPosition(state)
    val length = state.durationMs
    NxText(
        if (length == null) timeOf(position) else "${timeOf(position)} / ${timeOf(length)}",
        modifier = modifier,
        color = NxMedia.ink.copy(alpha = 0.8f),
        // Digits of one width, or the text shivers as it counts.
        style = NxType.labelMedium.copy(fontFeatureSettings = "tnum"),
        maxLines = 1,
    )
}

/** The sign of the volume, and to its left the measure of it while the pointer is there. The wheel turns it as well. */
@Composable
private fun Volume(sound: Sound, change: ChangeSound, glyph: Dp, onDragged: (Boolean) -> Unit) {
    val s = strings(MediaApi.ID)
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    var dragged by remember { mutableStateOf(false) }
    val now by rememberUpdatedState(sound)
    Row(
        Modifier.hoverable(hover).pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent()
                    if (event.type != PointerEventType.Scroll) continue
                    val turn = event.changes.first()
                    turn.consume()
                    change { it.turned(-turn.scrollDelta.y * VOLUME_STEP) }
                }
            }
        },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AnimatedVisibility(
            hovered || dragged,
            enter = fadeIn(Motion.fade) + expandHorizontally(Motion.fade.of(), expandFrom = Alignment.End),
            exit = fadeOut(Motion.fade) + shrinkHorizontally(Motion.fade.of(), shrinkTowards = Alignment.End),
        ) {
            Track(
                fraction = { now.heard },
                name = s.text("videoVolume"),
                modifier = Modifier.padding(horizontal = 8.dp).width(80.dp),
                onMove = { level -> change { Sound(level) } },
                onDragged = {
                    dragged = it
                    onDragged(it)
                },
            )
        }
        Glyph(volumeSign(sound), s.text(if (sound.heard == 0f) "videoUnmute" else "videoMute"), glyph) { change(Sound::toggled) }
    }
}

private fun volumeSign(sound: Sound): IconKey = when {
    sound.heard <= 0f -> NxIcon.VolumeOff
    sound.heard < 0.34f -> NxIcon.VolumeMute
    sound.heard < 0.67f -> NxIcon.VolumeDown
    else -> NxIcon.VolumeUp
}

/** A sign over a picture, [size] tall in a larger place to press. [shaded] where there is no shade under it. */
@Composable
internal fun Glyph(icon: IconKey, name: String, size: Dp, modifier: Modifier = Modifier, shaded: Boolean = false, onClick: () -> Unit) {
    Box(
        modifier.size(size + 16.dp).clip(CircleShape)
            .then(if (shaded) Modifier.background(NxMedia.scrim.copy(alpha = 0.4f)) else Modifier)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Symbol(icon, contentDescription = name, tint = NxMedia.ink, fill = 1f, size = size) }
}

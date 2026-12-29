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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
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
import dev.hivens.ui.icons.IconKey
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.icons.Symbol
import dev.hivens.ui.press.clickable
import dev.hivens.ui.theme.Motion
import dev.hivens.ui.theme.NxMedia

/**
 * A plain sign over a picture, [size] tall in a [room] to press. It says nothing where [onClick] is null and stands back.
 * [line] draws it as an outline.
 */
@Composable
internal fun Glyph(
    icon: IconKey,
    name: String,
    size: Dp,
    modifier: Modifier = Modifier,
    room: Dp = size + 19.dp,
    strength: Float = 1f,
    line: Boolean = false,
    onClick: (() -> Unit)?,
) {
    Box(
        modifier.size(room).clip(CircleShape).then(if (onClick == null) Modifier else Modifier.clickable(onClick = onClick)),
        contentAlignment = Alignment.Center,
    ) {
        Symbol(icon, contentDescription = name, tint = NxMedia.ink.copy(alpha = if (onClick == null) 0.25f else strength), fill = if (line) 0f else 1f, weight = if (line) 300 else 400, size = size)
    }
}

/** The corners that lead to the full screen, turned inwards on it. */
@Composable
internal fun FullGlyph(full: FullControl, size: Dp, room: Dp) = Glyph(
    if (full.on) FULLSCREEN_EXIT else FULLSCREEN,
    strings(MediaApi.ID).text(if (full.on) "videoExitFullscreen" else "videoFullscreen"),
    size, room = room, onClick = full.turn,
)

private val FULLSCREEN = IconKey.named("fullscreen")
private val FULLSCREEN_EXIT = IconKey.named("fullscreen_exit")

/** The sign of the volume, and to its left the measure of it while the pointer is there. The wheel turns it as well. */
@Composable
internal fun Volume(sound: Sound, change: ChangeSound, onDragged: (Boolean) -> Unit, size: Dp = 26.dp, room: Dp = 52.dp, strength: Float = QUIET) {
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
        Glyph(volumeSign(sound), s.text(if (sound.heard == 0f) "videoUnmute" else "videoMute"), size, room = room, strength = if (hovered) 1f else strength, line = true) { change(Sound::toggled) }
    }
}

private fun volumeSign(sound: Sound): IconKey = when {
    sound.heard <= 0f -> NxIcon.VolumeOff
    sound.heard < 0.34f -> NxIcon.VolumeMute
    sound.heard < 0.67f -> NxIcon.VolumeDown
    else -> NxIcon.VolumeUp
}

/**
 * Dark enough for white signs on a white picture over the [dark] foot, where they stand, and gone over the [fade] above it,
 * slower towards its end, so there is no line where it begins. From the top down with [hanging].
 */
@Composable
internal fun Shade(dark: Dp, fade: Dp, modifier: Modifier = Modifier, hanging: Boolean = false) {
    val scrim = NxMedia.scrim
    val whole = dark + fade
    val stops = remember(scrim, dark, fade, hanging) {
        val down = List(FADE_STOPS + 2) { i ->
            val part = i / FADE_STOPS.toFloat()
            if (i <= FADE_STOPS) fade / whole * part to scrim.copy(alpha = SHADE_AT_EDGE * part * part * (3 - 2 * part)) else 1f to scrim.copy(alpha = SHADE_AT_FOOT)
        }
        (if (hanging) down.map { (at, colour) -> 1f - at to colour }.reversed() else down).toTypedArray()
    }
    Box(modifier.fillMaxWidth().height(whole).background(Brush.verticalGradient(*stops)))
}

private const val FADE_STOPS = 8
private const val SHADE_AT_EDGE = 0.5f
private const val SHADE_AT_FOOT = 0.78f

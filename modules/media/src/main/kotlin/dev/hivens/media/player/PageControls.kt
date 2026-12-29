package dev.hivens.media.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.dp
import dev.hivens.i18n.api.strings
import dev.hivens.media.api.MediaApi
import dev.hivens.playback.api.PlaybackPhase
import dev.hivens.playback.api.PlaybackState
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.nx.NxMenuAlign
import dev.hivens.ui.theme.Motion
import dev.hivens.ui.theme.NxMedia
import dev.hivens.video.api.Video

/**
 * What a video on a page shows over its picture: its signs at the top right on a shade that hangs from the top, and at the
 * foot the line with the time and no row. The picture itself is pressed to play and to pause, and one that stands has the
 * sign of that in its middle. A finger presses the picture for the controls, so for [touch] the sign is there while it plays
 * as well. While it plays and nobody is at it there is the picture alone. Without [previews] the line has the times alone.
 */
@Composable
internal fun BoxScope.PageControls(shown: Boolean, state: PlaybackState, video: Video?, previews: Previews?, controls: Controls, sound: Sound?, changeSound: ChangeSound, touch: Boolean, onHeld: (Boolean) -> Unit) {
    val s = strings(MediaApi.ID)
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    var dragged by remember { mutableStateOf(false) }
    var asked by remember { mutableStateOf(false) }
    val tell by rememberUpdatedState(onHeld)
    LaunchedEffect(hovered, dragged, asked) { tell(hovered || dragged || asked) }
    val stands = state.phase == PlaybackPhase.Paused || state.phase == PlaybackPhase.Ended
    AnimatedVisibility(shown, Modifier.align(Alignment.TopCenter), enter = fadeIn(Motion.fade), exit = fadeOut(Motion.fade)) {
        Box(Modifier.fillMaxWidth()) {
            Shade(dark = 44.dp, fade = 40.dp, hanging = true)
            Row(Modifier.align(Alignment.TopEnd).padding(top = 15.dp, end = 16.dp).hoverable(hover), verticalAlignment = Alignment.CenterVertically) {
                if (sound != null) Volume(sound, changeSound, onDragged = { dragged = it }, size = 24.dp, room = 40.dp, strength = 1f)
                More(controls.settings, 24.dp, room = 40.dp, align = NxMenuAlign.End) { asked = it }
                controls.full?.let { FullGlyph(it, 24.dp, room = 40.dp) }
            }
        }
    }
    val pauses = touch && state.phase == PlaybackPhase.Playing
    AnimatedVisibility(shown && (stands || pauses), Modifier.align(Alignment.Center), enter = fadeIn(Motion.fade), exit = fadeOut(Motion.fade)) {
        val scrim = NxMedia.scrim
        Box(Modifier.size(112.dp).background(Brush.radialGradient(0f to scrim.copy(alpha = 0.6f), 0.5f to scrim.copy(alpha = 0.45f), 1f to scrim.copy(alpha = 0f))), contentAlignment = Alignment.Center) {
            val (sign, name) = when {
                pauses -> NxIcon.Pause to "audioPause"
                state.phase == PlaybackPhase.Ended -> NxIcon.RestartAlt to "videoReplay"
                else -> NxIcon.PlayArrow to "audioPlay"
            }
            Glyph(sign, s.text(name), 52.dp, room = 72.dp, onClick = controls.toggle)
        }
    }
    AnimatedVisibility(shown, Modifier.align(Alignment.BottomCenter), enter = fadeIn(Motion.fade), exit = fadeOut(Motion.fade)) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
            Shade(dark = 46.dp, fade = 40.dp)
            Column(Modifier.fillMaxWidth().hoverable(hover).padding(horizontal = 14.dp).padding(bottom = 4.dp)) {
                Time(state, strength = 0.9f)
                Timeline(state, loaded = 1f, video, previews, thumbAtRest = false, onSeek = controls.seek, onDragged = { dragged = it })
            }
        }
    }
}

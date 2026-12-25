package dev.hivens.media.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.hivens.i18n.api.strings
import dev.hivens.media.api.MediaApi
import dev.hivens.playback.api.PlaybackPhase
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.system.api.SystemKeys
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.layers.layerTrigger
import dev.hivens.ui.nx.NxSpinner
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.press.clickable
import dev.hivens.ui.press.onKeyDown
import dev.hivens.ui.theme.Motion
import dev.hivens.ui.theme.NxMedia
import dev.hivens.ui.theme.NxType
import dev.hivens.video.fetch.api.VideoFetch
import dev.hivens.video.fetch.api.VideoFetchKeys
import kotlinx.coroutines.delay

/** Where a player with controls stands, which is how large they are and how much of them there is. */
internal enum class Place { Page, Window }

/** The full screen as a control offers it: whether the video is on it, and the way there or back. */
internal class FullControl(val on: Boolean, val turn: () -> Unit)

/** How a video with controls is shown, apart from where it stands. */
internal data class Showing(
    val url: String,
    val poster: String? = null,
    val sound: Boolean = true,
    val paused: Boolean = false,
    val loop: Boolean = false,
    val fill: Boolean = false,
)

/**
 * A video by its address, with controls: on its way, playing, or saying why it does neither.
 *
 * [away] while another place shows its picture: the video is kept and goes on, and here is only the ground. [onStopped] is
 * where a stopped fetch leads, and without it the place says that it was stopped. [onClose] draws the way out.
 */
@Composable
internal fun WatchedVideo(
    showing: Showing,
    place: Place,
    modifier: Modifier = Modifier,
    away: Boolean = false,
    full: FullControl? = null,
    onStopped: (() -> Unit)? = null,
    onClose: (() -> Unit)? = null,
) {
    val fetch = rememberFetch(showing.url)
    if (fetch is VideoFetch.Ready) {
        val (viewing, viewings) = rememberViewing(showing.url, fetch.file, showing.sound, showing.paused, showing.loop)
            ?: return Waiting(showing, modifier, onClose) { Unplayable(showing.url, retry = null) }
        return Player(showing, viewing, viewings, place, modifier, away, full, onClose)
    }
    val s = strings(MediaApi.ID)
    val again = rememberScopedCommand(VideoFetchKeys.Fetch)
    val stop = rememberScopedCommand(VideoFetchKeys.Stop)
    val retry = again?.let { { it(showing.url) } }
    if (fetch == VideoFetch.Stopped && onStopped != null) LaunchedEffect(Unit) { onStopped() }
    Waiting(showing, modifier, onClose) {
        when (fetch) {
            is VideoFetch.Running -> FetchStatus(fetch, onStop = stop?.let { { it(showing.url) } })
            is VideoFetch.Failed -> Unplayable(showing.url, retry)
            VideoFetch.Elsewhere -> Unplayable(showing.url, retry = null)
            VideoFetch.Stopped -> Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                NxText(s.text("videoCancelled"), color = NxMedia.ink.copy(alpha = 0.85f), style = NxType.bodySmall)
                if (retry != null) LinkText(s.text("videoRetry"), retry)
            }
            is VideoFetch.Ready -> Unit
        }
    }
}

/** A video that does not play here: the way to try again, and the one to its own page. */
@Composable
private fun Unplayable(url: String, retry: (() -> Unit)?) {
    val s = strings(MediaApi.ID)
    val browse = rememberScopedCommand(SystemKeys.OpenUrl)
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        NxText(s.text("videoError"), color = NxMedia.ink.copy(alpha = 0.85f), style = NxType.bodySmall)
        if (retry != null) LinkText(s.text("videoRetry"), retry)
        if (browse != null) LinkText(s.text("videoOpenInBrowser")) { browse(url) }
    }
}

/** The still a video has before it plays, with [content] over it. */
@Composable
private fun Waiting(showing: Showing, modifier: Modifier, onClose: (() -> Unit)?, content: @Composable () -> Unit) {
    Box(modifier.background(Color.Black), contentAlignment = Alignment.Center) {
        if (showing.poster != null) {
            AsyncImage(showing.poster, contentDescription = null, contentScale = if (showing.fill) ContentScale.Crop else ContentScale.Fit, modifier = Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(NxMedia.scrim.copy(alpha = 0.55f)))
        }
        content()
        if (onClose != null) CloseGlyph(onClose, Modifier.align(Alignment.TopEnd))
    }
}

@Composable
private fun Player(
    showing: Showing,
    viewing: Viewing,
    viewings: Viewings,
    place: Place,
    modifier: Modifier,
    away: Boolean,
    full: FullControl?,
    onClose: (() -> Unit)?,
) {
    val video = viewing.video
    val state by video.playback.state.collectAsState()
    val sound by viewings.sound.collectAsState()
    val drive = remember(video) { Drive(video.playback) }
    val attention = remember { Attention() }
    val stands = state.phase == PlaybackPhase.Paused || state.phase == PlaybackPhase.Ended
    val controls = state.phase != PlaybackPhase.Failed && !away && (stands || attention.given)
    val turnFull by rememberUpdatedState(full?.turn)

    val focus = remember { FocusRequester() }
    // A layer opens with nothing focused, and the keys of a player over the window work at once.
    if (place == Place.Window) LaunchedEffect(focus) { focus.requestFocus() }
    LaunchedEffect(attention.moves, attention.held) {
        if (attention.held) return@LaunchedEffect
        delay(IDLE_MS)
        attention.given = false
    }
    Box(
        modifier
            .background(Color.Black)
            .onKeyDown { key ->
                if (place != Place.Window) return@onKeyDown false
                attention.stir()
                pressed(key, drive, viewings::changeSound, turnFull)
            }
            .pointerInput(attention) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        attention.touch = event.changes.firstOrNull()?.type == PointerType.Touch
                        when (event.type) {
                            PointerEventType.Move, PointerEventType.Enter -> attention.stir()
                            PointerEventType.Exit -> if (!attention.touch) attention.given = false
                        }
                    }
                }
            }
            .layerTrigger()
            .focusRequester(focus)
            // No indication: a ripple over a moving picture is noise. The controls take their own presses before this.
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                when {
                    // A finger has no way to look without pressing, so its first press asks for the controls alone.
                    attention.touch && !controls -> attention.stir()
                    attention.touch -> attention.given = false
                    attention.isSecondPress() && turnFull != null -> {
                        drive.toggle()
                        turnFull?.invoke()
                    }
                    else -> drive.toggle()
                }
            },
    ) {
        if (!away) {
            val size by video.size.collectAsState()
            if (!showing.fill) Ambient(video, size, running = state.playhead.running, Modifier.fillMaxSize())
            video.Picture(Modifier.fillMaxSize(), showing.fill)
        }
        when (state.phase) {
            PlaybackPhase.Opening -> OpeningSpinner(Modifier.align(Alignment.Center))
            PlaybackPhase.Failed -> Box(Modifier.align(Alignment.Center)) { Unplayable(showing.url, retry = null) }
            else -> Unit
        }
        // Both fade: a bar that appears in one frame over a moving picture reads as a fault of the video.
        AnimatedVisibility(controls, Modifier.align(Alignment.BottomCenter), enter = fadeIn(Motion.fade), exit = fadeOut(Motion.fade)) {
            ControlBar(place, state, drive, video, viewing.previews, sound.takeIf { showing.sound }, viewings::changeSound, full, onHeld = { attention.held = it })
        }
        if (onClose != null) {
            AnimatedVisibility(controls || state.phase == PlaybackPhase.Failed, Modifier.align(Alignment.TopEnd), enter = fadeIn(Motion.fade), exit = fadeOut(Motion.fade)) {
                CloseGlyph(onClose)
            }
        }
    }
}

/** Only for an opening that takes long enough to wonder about. */
@Composable
private fun OpeningSpinner(modifier: Modifier) {
    var late by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(SPINNER_AFTER_MS)
        late = true
    }
    if (late) NxSpinner(modifier.size(36.dp), color = NxMedia.ink)
}

@Composable
private fun CloseGlyph(onClose: () -> Unit, modifier: Modifier = Modifier) =
    Glyph(NxIcon.Close, strings(MediaApi.ID).text("videoClose"), 24.dp, modifier.padding(12.dp), shaded = true, onClick = onClose)

/** Whether somebody is at the player: a pointer that moved a moment ago, a key, or a hand on a control. */
@Stable
private class Attention {
    var moves by mutableIntStateOf(0)
        private set
    var given by mutableStateOf(false)

    /** A control is held or the pointer rests on them, which outlasts the moment. */
    var held by mutableStateOf(false)
    var touch = false
    private var pressedAt = 0L

    fun stir() {
        given = true
        moves++
    }

    fun isSecondPress(): Boolean {
        val now = System.nanoTime()
        val second = now - pressedAt < SECOND_PRESS_NANOS
        pressedAt = if (second) 0L else now
        return second
    }
}

/** What the keys of every player do. True for one that did something. */
private fun pressed(key: Key, drive: Drive, changeSound: ChangeSound, full: (() -> Unit)?): Boolean {
    when (key) {
        Key.Spacebar, Key.K, Key.MediaPlayPause -> drive.toggle()
        Key.DirectionLeft -> drive.skip(-SKIP_MS)
        Key.DirectionRight -> drive.skip(SKIP_MS)
        Key.MoveHome -> drive.seek(0L)
        Key.DirectionUp -> changeSound { it.turned(VOLUME_STEP) }
        Key.DirectionDown -> changeSound { it.turned(-VOLUME_STEP) }
        Key.M -> changeSound(Sound::toggled)
        Key.F -> if (full != null) full() else return false
        else -> return false
    }
    return true
}

/** The time that is left until the controls go, once nobody moves. */
private const val IDLE_MS = 2_500L
private const val SPINNER_AFTER_MS = 300L
private const val SECOND_PRESS_NANOS = 300_000_000L
internal const val SKIP_MS = 10_000L
internal const val VOLUME_STEP = 0.05f

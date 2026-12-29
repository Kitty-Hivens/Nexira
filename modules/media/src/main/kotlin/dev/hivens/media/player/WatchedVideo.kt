package dev.hivens.media.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.hivens.i18n.api.strings
import dev.hivens.media.api.MediaApi
import dev.hivens.media.api.VideoShow
import dev.hivens.playback.api.PlaybackPhase
import dev.hivens.playback.api.PlaybackState
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.sound.api.LocalSoundOut
import dev.hivens.sound.api.SoundOut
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
import dev.hivens.video.api.VideoKeys
import dev.hivens.video.fetch.api.VideoFetch
import dev.hivens.video.fetch.api.VideoFetchKeys
import dev.hivens.video.fetch.api.VideoQuality
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.flow.map

/** Where a player with controls stands, which is what they are and where. */
internal enum class Place { Page, Window }

/** The full screen as a control offers it: whether the video is on it, whether the video [entered] it, and the way there or back. */
internal class FullControl(val on: Boolean, val entered: Boolean = false, val turn: () -> Unit)

/** How a video with controls is shown, apart from where it stands. */
internal data class Showing(
    val show: VideoShow,
    val sound: Boolean = true,
    val paused: Boolean = false,
    val loop: Boolean = false,
    val fill: Boolean = false,
)

/**
 * A video by its address, with controls: on its way, playing, or saying why it does neither.
 *
 * [away] while another place shows its picture: the video is kept and goes on, and here is only the ground. [onStopped] is
 * where a stopped fetch leads, and without it the place says that it was stopped. [onClose] draws the way out. One that is
 * [asked] for plays as it comes, however it was left.
 */
@Composable
internal fun WatchedVideo(
    showing: Showing,
    place: Place,
    modifier: Modifier = Modifier,
    away: Boolean = false,
    full: FullControl? = null,
    among: Among? = null,
    onStopped: (() -> Unit)? = null,
    onClose: (() -> Unit)? = null,
    asked: Boolean = false,
) {
    val url = showing.show.url
    val fetch = rememberFetch(url)
    val stop = rememberScopedCommand(VideoFetchKeys.Stop)
    val again = rememberScopedCommand(VideoFetchKeys.Fetch)
    if (fetch == VideoFetch.Stopped && onStopped != null) LaunchedEffect(Unit) { onStopped() }

    // Saved with the page, so a place that is come back to shows its video as it was left, and one that begins anew plays it.
    var begun by rememberSaveable(url) { mutableStateOf(false) }
    val back = remember(url) { begun }
    val quick = rememberScopedSource(VideoKeys.Quick).valueOrNull()
    val setQuick = rememberScopedCommand(VideoKeys.SetQuick)
    val anew = if (place == Place.Page) !begun else asked
    val viewing = if (fetch is VideoFetch.Ready) rememberViewing(url, fetch.file, showing.sound, showing.paused || back, showing.loop, anew, quick == true) else null
    if (viewing != null) LaunchedEffect(url) { begun = true }
    val viewings = rememberScopedSource(ViewingsKey).valueOrNull()
    val video = viewing?.video
    val state = video?.playback?.state?.collectAsState()?.value
    val drive = remember(video) { video?.let { Drive(it.playback) } }
    val sound = viewings?.sound?.collectAsState()?.value ?: Sound()
    val changeSound: ChangeSound = { change -> viewings?.changeSound(change) }

    val attention = remember { Attention() }
    val stands = state?.phase == PlaybackPhase.Paused || state?.phase == PlaybackPhase.Ended
    val broken = state?.phase == PlaybackPhase.Failed || fetch is VideoFetch.Ready && viewing == null
    val way = among?.let { ways(it, viewing, drive, state) }
    val about = rememberAbout(url)
    val setQuality = rememberScopedCommand(VideoFetchKeys.SetQuality)
    val browse = rememberScopedCommand(SystemKeys.OpenUrl)
    val copy = rememberScopedCommand(SystemKeys.CopyText)
    var facts by remember { mutableStateOf(false) }
    val settings = Settings(
        qualities = about?.qualities.orEmpty(),
        quality = (fetch as? VideoFetch.Ready)?.quality,
        setQuality = setQuality?.let { set -> { set(VideoQuality(url, it)) } },
        rate = state?.playhead?.rate ?: 1f,
        setRate = video?.playback?.takeUnless { broken }?.let { it::setRate },
        loop = viewing?.loop == true,
        setLoop = viewing?.let { it::repeat },
        browse = browse?.let { { it(url) } },
        copyLink = copy?.let { { it(url) } },
        quick = quick == true,
        setQuick = setQuick?.takeIf { quick != null }?.let { set -> { on -> set(on) } },
        facts = facts,
        setFacts = { on: Boolean -> facts = on }.takeIf { place == Place.Window && state != null && !broken },
    )
    val controls = Controls(
        toggle = viewing?.takeUnless { broken }?.let { it::toggle },
        stop = stop?.takeIf { fetch is VideoFetch.Running }?.let { { it(url) } },
        seek = { drive?.seek(it) },
        skip = { drive?.skip(it) },
        among = way,
        full = full,
        settings = settings,
    )
    val keys by rememberUpdatedState(controls)
    if (place == Place.Window) {
        // Asked for once: another file of the same video goes on as the one before it.
        var asks by remember { mutableStateOf(asked) }
        LaunchedEffect(viewing) {
            if (viewing == null) return@LaunchedEffect
            if (asks) viewing.begin() else viewing.comeBack()
            asks = false
        }
        LaunchedEffect(video) {
            val phases = video?.playback?.state?.map { it.phase }?.distinctUntilChanged() ?: return@LaunchedEffect
            // One that was over before it came here is shown, and leads on once it has ended here.
            phases.dropWhile { it == PlaybackPhase.Ended }.collect { if (it == PlaybackPhase.Ended && !keys.settings.loop) keys.among?.next?.invoke() }
        }
    }

    LaunchedEffect(attention.moves, attention.held) {
        if (attention.held) return@LaunchedEffect
        delay(IDLE_MS)
        attention.given = false
    }
    val focus = remember { FocusRequester() }
    // A layer opens with nothing focused, and the keys of a player over the window work at once.
    if (place == Place.Window) LaunchedEffect(focus) { focus.requestFocus() }
    // Held while the pointer is elsewhere: over a menu of theirs, or beyond the edge in a drag.
    val shown = !away && (stands || attention.given || attention.held)
    var room by remember { mutableStateOf(IntSize.Zero) }

    // The video is what is heard here, and not the presses on it.
    CompositionLocalProvider(LocalSoundOut provides SoundOut.Silent) { Box(
        modifier
            .background(Color.Black)
            .onSizeChanged { room = it }
            .onKeyDown { key ->
                if (place != Place.Window) return@onKeyDown false
                attention.stir()
                pressed(key, keys, changeSound)
            }
            .watched(attention)
            .layerTrigger()
            .focusRequester(focus)
            // No indication: a ripple over a moving picture is noise. The controls take their own presses before this.
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                when {
                    // A finger has no way to look without pressing, so its first press asks for the controls alone.
                    attention.touch && !shown -> attention.stir()
                    attention.touch -> attention.given = false
                    attention.isSecondPress() && keys.full != null -> {
                        keys.toggle?.invoke()
                        keys.full?.turn?.invoke()
                    }
                    else -> keys.toggle?.invoke()
                }
            },
    ) {
        if (video != null && !away) {
            val size by video.size.collectAsState()
            if (size == null) Still(showing)
            if (!showing.fill) Ambient(video, size, running = state?.playhead?.running == true, Modifier.fillMaxSize())
            video.Picture(Modifier.fillMaxSize(), showing.fill)
        } else if (video == null) {
            Still(showing)
        }
        when {
            broken || fetch is VideoFetch.Failed || fetch == VideoFetch.Elsewhere || fetch == VideoFetch.Stopped ->
                Unplayable(url, stopped = fetch == VideoFetch.Stopped, retry = again?.takeIf { fetch is VideoFetch.Failed || fetch == VideoFetch.Stopped }?.let { { it(url) } }, Modifier.align(Alignment.Center))
            fetch is VideoFetch.Running && place == Place.Page -> FetchStatus(fetch, Modifier.align(Alignment.Center), controls.stop)
            fetch is VideoFetch.Running -> Ring(Modifier.align(Alignment.Center))
            state?.phase == PlaybackPhase.Opening -> LateRing(Modifier.align(Alignment.Center))
        }
        when (place) {
            Place.Page -> if (state != null && !broken) PageControls(shown, state, video, viewing.previews.takeIf { room.takesPreviews(LocalDensity.current) }, controls, sound.takeIf { showing.sound }, changeSound, attention.touch) { attention.held = it }
            Place.Window -> {
                val caption = remember(showing.show, about, state?.tags) { captionOf(showing.show, about, state?.tags.orEmpty()) }
                // While it is on its way there is nothing under the bar to look at, so it stays.
                Fading(shown || state == null || broken, Modifier.align(Alignment.BottomCenter)) {
                    val running = fetch as? VideoFetch.Running
                    val coming = running ?: (fetch as? VideoFetch.Ready)?.next
                    WindowBar(
                        caption, state?.takeUnless { broken }, loaded = if (running == null) 1f else running.fraction ?: 0f, status = coming?.let { stateOf(it) },
                        video, viewing?.previews, controls, sound, changeSound,
                    ) { attention.held = it }
                }
                // On the full screen it entered, the way out is the sign it came by.
                if (onClose != null && full?.entered != true) Fading(shown || state == null || broken, Modifier.align(Alignment.TopCenter)) { WayOut(onClose) }
                if (facts && video != null && state != null && !broken) {
                    val size by video.size.collectAsState()
                    Facts(size, room, settings, state, sound, video, Modifier.align(Alignment.TopStart).padding(16.dp))
                }
            }
        }
    } }
}

/** Both ends fade: a bar that appears in one frame over a moving picture reads as a fault of the video. */
@Composable
private fun Fading(shown: Boolean, modifier: Modifier, content: @Composable () -> Unit) =
    AnimatedVisibility(shown, modifier, enter = fadeIn(Motion.fade), exit = fadeOut(Motion.fade)) { content() }

@Composable
private fun WayOut(onClose: () -> Unit) = Box(Modifier.fillMaxWidth()) {
    Shade(dark = 44.dp, fade = 40.dp, hanging = true)
    Glyph(NxIcon.Close, strings(MediaApi.ID).text("videoClose"), 24.dp, Modifier.align(Alignment.TopEnd).padding(top = 10.dp, end = 10.dp), room = 52.dp, onClick = onClose)
}

/** Going on from [among]: the video that is left steps aside, and back leads to the start first. */
private fun ways(among: Among, viewing: Viewing?, drive: Drive?, state: PlaybackState?): Among {
    fun leaving(go: () -> Unit): () -> Unit = {
        viewing?.stepAside()
        go()
    }
    val back = among.previous?.let(::leaving)
    return Among(
        previous = if (drive == null || state == null) back else ({ if (drive.position() > START_AGAIN_MS || back == null) drive.seek(0L) else back() }),
        next = among.next?.let(::leaving),
    )
}

/** What the video has before its picture is there. */
@Composable
private fun BoxScope.Still(showing: Showing) {
    val poster = showing.show.posterUrl ?: return
    AsyncImage(poster, contentDescription = null, contentScale = if (showing.fill) ContentScale.Crop else ContentScale.Fit, modifier = Modifier.matchParentSize())
    Box(Modifier.matchParentSize().background(NxMedia.scrim.copy(alpha = 0.55f)))
}

/** A video that does not play here: the way to try again, and the one to its own page. */
@Composable
private fun Unplayable(url: String, stopped: Boolean, retry: (() -> Unit)?, modifier: Modifier) {
    val s = strings(MediaApi.ID)
    val browse = rememberScopedCommand(SystemKeys.OpenUrl)
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        NxText(s.text(if (stopped) "videoCancelled" else "videoError"), color = NxMedia.ink.copy(alpha = 0.85f), style = NxType.bodySmall)
        if (retry != null) LinkText(s.text("videoRetry"), retry)
        if (browse != null && !stopped) LinkText(s.text("videoOpenInBrowser")) { browse(url) }
    }
}

@Composable
private fun Ring(modifier: Modifier) = NxSpinner(modifier.size(64.dp), color = NxMedia.ink.copy(alpha = 0.87f), strokeWidth = 5.dp)

/** Only for an opening that takes long enough to wonder about. */
@Composable
private fun LateRing(modifier: Modifier) {
    var late by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(RING_AFTER_MS)
        late = true
    }
    if (late) Ring(modifier)
}

/** Whether somebody is at the player: a pointer that moved a moment ago, a key, or a hand on a control. */
@Stable
private class Attention {
    var moves by mutableIntStateOf(0)
        private set
    var given by mutableStateOf(false)

    /** A control is held or the pointer rests on them, which outlasts the moment. */
    var held by mutableStateOf(false)

    /** Whether the last pointer here was a finger. */
    var touch by mutableStateOf(false)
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

private fun Modifier.watched(attention: Attention): Modifier = pointerInput(attention) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            attention.touch = event.changes.firstOrNull()?.type == PointerType.Touch
            when (event.type) {
                // A finger on the picture is never quite still, and whether its press is the first one is asked as it lifts.
                PointerEventType.Move, PointerEventType.Enter -> if (!attention.touch) attention.stir()
                PointerEventType.Exit -> if (!attention.touch) attention.given = false
            }
        }
    }
}

/** What the keys of every player do. True for one that did something. */
private fun pressed(key: Key, controls: Controls, changeSound: ChangeSound): Boolean {
    when (key) {
        Key.Spacebar, Key.K, Key.MediaPlayPause -> controls.toggle?.invoke()
        Key.DirectionLeft -> controls.skip(-SKIP_MS)
        Key.DirectionRight -> controls.skip(SKIP_MS)
        Key.MoveHome -> controls.seek(0L)
        Key.DirectionUp -> changeSound { it.turned(VOLUME_STEP) }
        Key.DirectionDown -> changeSound { it.turned(-VOLUME_STEP) }
        Key.M -> changeSound(Sound::toggled)
        Key.R -> controls.settings.setLoop?.invoke(!controls.settings.loop) ?: return false
        Key.N, Key.MediaNext -> controls.among?.next?.invoke() ?: return false
        Key.P, Key.MediaPrevious -> controls.among?.previous?.invoke() ?: return false
        Key.F -> controls.full?.turn?.invoke() ?: return false
        else -> return false
    }
    return true
}

/** Whether a picture over the timeline leaves anything of the video to see. */
private fun IntSize.takesPreviews(density: Density): Boolean = with(density) { width.toDp() >= 360.dp && height.toDp() >= 200.dp }

/** The time that is left until the controls go, once nobody moves. */
private const val IDLE_MS = 2_500L
private const val RING_AFTER_MS = 300L
private const val SECOND_PRESS_NANOS = 300_000_000L

/** Further in than this, back is the start of the same video. */
private const val START_AGAIN_MS = 3_000L
internal const val SKIP_MS = 10_000L
internal const val VOLUME_STEP = 0.05f

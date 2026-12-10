package dev.hivens.media.player

import dev.hivens.ui.nx.NxSpinner
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.theme.NxType
import androidx.compose.foundation.background
import dev.hivens.ui.diag.SkinemaGate
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.RememberObserver
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.hivens.skinema.compose.VideoScale
import dev.hivens.skinema.compose.VideoSurface
import dev.hivens.skinema.compose.rememberPlayerState
import dev.hivens.skinema.libav.HwAccel
import dev.hivens.audio.api.AudioKeys
import dev.hivens.audio.api.AudioRole
import dev.hivens.audio.api.AudioStream
import dev.hivens.skinema.audio.PcmSink
import dev.hivens.skinema.libav.MediaInput
import dev.hivens.skinema.player.VideoPlayer as SkinemaPlayer
import dev.hivens.i18n.api.strings
import dev.hivens.media.api.MediaApi
import dev.hivens.ui.icons.IconKey
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.icons.Symbol
import dev.hivens.ui.layers.Layer
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.ui.press.clickable
import dev.hivens.ui.theme.Motion
import dev.hivens.ui.theme.NxMedia
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.slf4j.LoggerFactory
import java.nio.file.Path
import kotlin.math.abs
import kotlin.time.Duration.Companion.milliseconds

private val log = LoggerFactory.getLogger("VideoPlayer")

/**
 * Interactive video player over a LOCAL file (Skinema is local-only, so a URL goes
 * through [VideoMedia]/[rememberVideoResolution] first). Draws frames via Skinema's
 * [VideoSurface] and overlays transport chrome: play/pause, a seek scrubber on
 * the real seek, a timecode, a volume control and a fullscreen affordance.
 * Clicking the picture toggles playback. The controls reveal on hover, hide
 * after a moment of stillness and stay up whenever playback is not running.
 *
 * @param handoff carries the position, volume and play state between two players
 *   over the same file, which is what makes the swap into and out of fullscreen a
 *   continuation rather than a restart.
 * @param onRequestFullscreen when set, shows a fullscreen button calling it.
 * @param onExitFullscreen when set, shows the same control inverted: the way
 *   back belongs next to the way in, not only in a corner cross that reads as
 *   "stop watching".
 */
@Composable
internal fun VideoPlayer(
    path: Path,
    modifier: Modifier = Modifier,
    autoPlay: Boolean = true,
    loop: Boolean = false,
    audio: Boolean = true,
    startMuted: Boolean = false,
    showControls: Boolean = true,
    scale: VideoScale = VideoScale.Fit,
    handoff: VideoHandoff? = null,
    onRequestFullscreen: (() -> Unit)? = null,
    onExitFullscreen: (() -> Unit)? = null,
) {
    // Skinema disabled by boot recovery -> render the same unavailable chrome the
    // Failed state shows, without constructing the native player.
    if (!SkinemaGate.enabled) {
        VideoUnavailable(modifier)
        return
    }
    val video = rememberInlineVideo(path, loop, audio, handoff?.let { if (it.muted) 0f else it.volume } ?: 1f) ?: run {
        VideoUnavailable(modifier)
        return
    }
    // Same chrome again when the natives themselves would not load: the engine
    // is built during composition, so an unhandled failure there is the window
    // going down rather than one video refusing to play.
    val player = video.player ?: run {
        VideoUnavailable(modifier)
        return
    }

    val scope = rememberCoroutineScope()
    val state = rememberPlayerState(player)
    val isPlaying = state == SkinemaPlayer.State.Playing
    val ended = state == SkinemaPlayer.State.Ended

    var muted by remember(player) { mutableStateOf(handoff?.muted ?: startMuted) }
    var volume by remember(player) { mutableStateOf(handoff?.volume ?: 1f) }
    LaunchedEffect(player, muted, volume) {
        player.setVolume(if (muted) 0f else volume)
        handoff?.let { it.volume = volume; it.muted = muted }
    }

    // Land where the previous player stood before anything is heard: skinema
    // opens playing, and the seek is queued behind the open on its own thread.
    //
    // Exact, so the swap into and out of the full screen resumes on the frame it
    // left. Inexact it landed on the keyframe before, which on an ordinary encode
    // rewound a second or two every time the view changed.
    LaunchedEffect(player) {
        handoff?.positionNanos?.takeIf { it > 0L }?.let { player.seek(it, exact = true) }
        if (!(handoff?.playing ?: autoPlay)) player.pause()
    }

    var positionNanos by remember(player) { mutableStateOf(handoff?.positionNanos ?: 0L) }
    var scrubbing by remember(player) { mutableStateOf(false) }
    LaunchedEffect(player) {
        while (true) {
            if (!scrubbing) {
                positionNanos = player.positionNanos()
                handoff?.positionNanos = positionNanos
            }
            // Only settled states are worth carrying: an Opening player is not
            // paused, it has not started, and recording that would hand the next
            // player a false "was stopped".
            when (player.state) {
                SkinemaPlayer.State.Playing -> handoff?.playing = true
                SkinemaPlayer.State.Paused  -> handoff?.playing = false
                else                        -> Unit
            }
            delay(200.milliseconds)
        }
    }
    val durationNanos = player.durationNanos ?: 0L

    val togglePlayback = {
        when {
            isPlaying -> player.pause()
            // The keyframe at zero is zero, so inexact lands in the same place.
            ended     -> player.seek(0L, exact = false)
            else      -> player.resume()
        }
    }

    // Reveal on hover, hide after a beat of stillness, and stay up whenever
    // playback is not running. Controls parked over the picture for the whole
    // runtime were the complaint, and a pointer resting on the frame is not a
    // request to keep them.
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    var lastPointerNanos by remember(player) { mutableStateOf(0L) }
    var pointerIdle by remember(player) { mutableStateOf(false) }
    LaunchedEffect(player, lastPointerNanos, isPlaying) {
        pointerIdle = false
        if (isPlaying) {
            delay(CONTROLS_IDLE_MS.milliseconds)
            pointerIdle = true
        }
    }
    val controlsShown = showControls && (!isPlaying || (hovered && !pointerIdle))

    Box(
        modifier
            .hoverable(hover)
            // Play/pause by clicking the frame is the first thing anyone tries.
            // No indication: a ripple over a moving picture is noise, and the
            // transport buttons consume their own clicks before this sees them.
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication        = null,
                onClick           = togglePlayback,
            )
            .pointerInput(player) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.type == PointerEventType.Move) lastPointerNanos = System.nanoTime()
                    }
                }
            },
    ) {
        VideoSurface(player, Modifier.fillMaxSize(), scale = scale)

        when (state) {
            SkinemaPlayer.State.Opening, SkinemaPlayer.State.Seeking ->
                NxSpinner(Modifier.align(Alignment.Center).size(36.dp), color = NxMedia.ink)
            is SkinemaPlayer.State.Failed -> VideoUnavailable(Modifier.fillMaxSize())
            else -> {}
        }

        // Faded rather than switched. The whole transport appearing and vanishing in
        // one frame over a moving picture reads as a glitch in the video rather than
        // as chrome arriving, and the timing is the look's to answer, not a literal
        // here: Motion.fade is what everything else in the launcher appears on.
        AnimatedVisibility(
            visible  = controlsShown && state !is SkinemaPlayer.State.Failed,
            enter    = fadeIn(Motion.fade),
            exit     = fadeOut(Motion.fade),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            VideoControls(
                isPlaying     = isPlaying,
                ended         = ended,
                positionNanos = positionNanos,
                durationNanos = durationNanos,
                muted         = muted,
                volume        = volume,
                showVolume    = audio,
                fullscreen    = when {
                    onExitFullscreen != null    -> FullscreenControl.Exit
                    onRequestFullscreen != null -> FullscreenControl.Enter
                    else                        -> FullscreenControl.None
                },
                onPlayPause   = togglePlayback,
                // A ten second step that lands on the keyframe before is not a ten
                // second step, so these are exact.
                onSkipBack    = { player.seekBy(-SKIP_NANOS, exact = true) },
                onSkipForward = { player.seekBy(SKIP_NANOS, exact = true) },
                // Takes the hold where it landed and moves the thumb there, and seeks
                // nothing. A press used to seek inexactly here and then exactly on
                // release, and the release read the first of those two landings back
                // into the readout, so a tap on the track jumped to where it was
                // pressed and then sideways by a keyframe. A press is one seek.
                onScrubStart  = { frac ->
                    scrubbing = true
                    positionNanos = (frac * durationNanos).toLong()
                },
                // Exact, which is what the library's own guide says a timeline scrubber
                // asks for: an exact seek shows the target keyframe at once as a preview
                // and then lands on the frame as it decodes forward. So the picture
                // follows the hand immediately AND ends up where it was asked, and the
                // preview this issue wanted is the library's, not something to build.
                //
                // Inexact was the opposite choice and cost two rounds of work: it lands
                // only on the keyframe, so following the hand meant one seek per pointer
                // move, and a throttle had to be invented to survive the storm. The guide
                // names inexact for skip buttons, not for this.
                onScrub       = { frac ->
                    positionNanos = (frac * durationNanos).toLong()
                    if (durationNanos > 0) player.seek(positionNanos, exact = true)
                },
                // Exact since skinema 0.10.0. It used to be inexact because an exact
                // landing on a GPU decode ended the player: a refused frame download
                // was fatal, so a hundred exact seeks died around the forty eighth
                // while the same run asked inexactly was clean. 0.10.0 makes a
                // refused download cost that one picture, drops the session to the
                // CPU after three in a row, and the release notes name this very
                // workaround as no longer needed. WallpaperSession.seek carries the
                // old measurement.
                //
                // The thumb is still held where the hand left it until the player
                // says where it landed, and then moves once. Letting go of it at once
                // showed the asked for position and the poller below replaced it a
                // fifth of a second later, which is two movements for one press. That
                // is worth keeping even now the two agree: the seek is still
                // asynchronous, so the readout would otherwise run ahead of the
                // picture.
                onScrubEnd    = { frac ->
                    if (durationNanos <= 0) {
                        scrubbing = false
                    } else {
                        scope.launch {
                            val asked = (frac * durationNanos).toLong()
                            try {
                                player.seek(asked, exact = true)
                                withTimeoutOrNull(LANDING_MS) { awaitLanding(player, asked) }
                                positionNanos = player.positionNanos()
                            } finally {
                                // Whatever happened, the readout has to start
                                // following the player again, or it is frozen for
                                // the rest of the session.
                                scrubbing = false
                            }
                        }
                    }
                },
                onToggleMute  = { muted = !muted },
                onVolume      = { v -> volume = v; if (v > 0f) muted = false },
                onFullscreen  = { (onExitFullscreen ?: onRequestFullscreen)?.invoke() },
            )
        }
    }
}

/**
 * One skinema player over one file, released when the composition that asked for
 * it goes away.
 *
 * A [RememberObserver] rather than a `DisposableEffect`, because the decode
 * thread starts inside the constructor, i.e. during composition: a composition
 * abandoned before it applies never runs its effects, and the player made for it
 * would be left running with nothing holding a reference to close it.
 *
 * The close itself is handed to the app scope. It joins the decode thread, which
 * may be in the middle of a seek run, and the swap between the inline player and
 * the fullscreen one disposes this player while the user is waiting for the
 * other, which is exactly where that join would be felt as a frozen window.
 */
private class InlineVideo(
    path: Path,
    loop: Boolean,
    audio: Boolean,
    sink: PcmSink?,
    volume: Float,
    private val closeScope: CoroutineScope,
) : RememberObserver {

    /**
     * Hardware decode where a device is available (AUTO falls back to software
     * per file), so a 4K clip is not decoded on the CPU.
     *
     * [sink] is where the sound goes: the launcher's own stream where a provider
     * answers the audio contract, and null to let the player open a line for
     * itself. Handed in at construction because that is the only moment it can be:
     * the player closes the sink it was given, and it can only do that once it has
     * one, so a constructor that throws leaves the stream ours to close.
     *
     * [volume] is passed here rather than set after. The audio thread opens the
     * device and writes its first chunk on its own schedule, so there is no moment
     * after the constructor that reliably beats it: a player resumed muted used to
     * let a chunk through at full before the effect that sets the level ran.
     *
     * Null when the media natives will not load. That failure is a
     * [LinkageError] rather than an exception, and it lands during composition,
     * so it used to leave the caller with nothing to catch it.
     */
    val player: SkinemaPlayer? = try {
        SkinemaPlayer(input = MediaInput.File(path), loop = loop, audio = audio, sink = sink, volume = volume, hardware = HwAccel.AUTO)
    } catch (e: LinkageError) {
        log.error("Video natives unavailable for {}", path, e)
        val _ = runCatching { sink?.close() }
        null
    } catch (e: Exception) {
        val _ = runCatching { sink?.close() }
        throw e
    }

    @Volatile
    private var released = false

    override fun onRemembered() = Unit

    override fun onForgotten() = release()

    override fun onAbandoned() = release()

    private fun release() {
        if (released) return
        released = true
        val engine = player ?: return
        closeScope.launch(Dispatchers.IO) { engine.close() }
    }
}

/** What a video shows when there is no engine to play it: the disabled module, absent natives, a file that failed. */
@Composable
private fun VideoUnavailable(modifier: Modifier) {
    Box(modifier, contentAlignment = Alignment.Center) {
        NxText(
            text  = strings(MediaApi.ID).text("videoError"),
            color = NxMedia.ink.copy(alpha = 0.85f),
            style = NxType.bodyMedium,
        )
    }
}

/**
 * One player over one file, with the launcher's own audio stream where something answers the audio
 * contract.
 *
 * Without that stream skinema opens a line for itself, which the mixer shows as an anonymous row
 * named after the virtual machine: no icon, no role, a volume belonging to the whole JVM, and a
 * buffer that keeps playing at the old level for a fifth of a second after the level is changed.
 *
 * The stream is opened once per player rather than per composition, which is what `remember` on the
 * same keys gives: it is the player that closes it.
 */
@Composable
private fun rememberInlineVideo(path: Path, loop: Boolean, audio: Boolean, volume: Float): InlineVideo? {
    val closeScope = rememberScopedSource(VideoSourcesKey).valueOrNull()?.closeScope ?: return null
    val output = rememberScopedSource(AudioKeys.Output).valueOrNull()
    val named = strings(MediaApi.ID).text("videoStream")
    return remember(path, loop, audio) {
        // The role is what the desktop acts on: a video is paused by the picture and ducked like a
        // picture, not like the music player. The depth is the picture's, which it is by default,
        // and it is also how long the picture waits after a seek, since the stream carries its
        // clock. Silent players ask for nothing, since a player with no sound never opens the sink
        // it is handed.
        val sink = if (audio) output?.open(AudioStream(AudioRole.Video, name = named)) else null
        InlineVideo(path, loop, audio, sink, volume, closeScope)
    }
}

/**
 * Full-window video over a scrim, dismissed by the close button, a backdrop click
 * or Esc. Takes a URL ([VideoMedia] resolves it from the on-disk cache, a hit
 * after the inline view) and always plays with sound + controls.
 *
 * A modal layer of the window: Escape and back close it from the window's dismiss
 * stack. It covers the whole window, so a press on it is never one outside it.
 */
@Composable
internal fun FullscreenVideoWithHandoff(
    url: String,
    posterUrl: String? = null,
    handoff: VideoHandoff? = null,
    onDismiss: () -> Unit,
) {
    val s = strings(MediaApi.ID)
    Layer(visible = true, modal = true, onDismissRequest = onDismiss, dismissOnOutsidePress = false) {
        Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
            VideoMedia(
                url          = url,
                thumbUrl     = posterUrl,
                modifier     = Modifier.fillMaxSize(),
                autoPlay     = true,
                loop         = false,
                audio        = true,
                showControls = true,
                scale        = VideoScale.Fit,
                handoff      = handoff,
                // The way back sits next to the way in, on the transport itself.
                // The corner cross stays for "I am done watching".
                onExitFullscreen = onDismiss,
                // Nothing to fall back to inside a full-window overlay: stopping
                // the download closes it.
                onCancelled  = onDismiss,
            )
            VideoIconButton(
                icon     = NxIcon.Close,
                desc     = s.text("videoExitFullscreen"),
                onClick  = onDismiss,
                size     = 40.dp,
                modifier = Modifier.align(Alignment.TopEnd).padding(16.dp),
            )
        }
    }
}

@Composable
private fun VideoControls(
    isPlaying: Boolean,
    ended: Boolean,
    positionNanos: Long,
    durationNanos: Long,
    muted: Boolean,
    volume: Float,
    showVolume: Boolean,
    fullscreen: FullscreenControl,
    onPlayPause: () -> Unit,
    onSkipBack: () -> Unit,
    onSkipForward: () -> Unit,
    onScrubStart: (Float) -> Unit,
    onScrub: (Float) -> Unit,
    onScrubEnd: (Float) -> Unit,
    onToggleMute: () -> Unit,
    onVolume: (Float) -> Unit,
    onFullscreen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val s = strings(MediaApi.ID)
    val frac = if (durationNanos > 0L) (positionNanos.toFloat() / durationNanos).coerceIn(0f, 1f) else 0f
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Transparent, NxMedia.scrim.copy(alpha = 0.6f))))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        MediaSlider(fraction = frac, onStart = onScrubStart, onChange = onScrub, onEnd = onScrubEnd, modifier = Modifier.fillMaxWidth())
        Row(
            verticalAlignment     = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier              = Modifier.fillMaxWidth(),
        ) {
            VideoIconButton(icon = NxIcon.Replay10, desc = s.text("videoSkipBack"), onClick = onSkipBack, size = 30.dp)
            VideoIconButton(
                icon    = if (isPlaying) NxIcon.Pause else NxIcon.PlayArrow,
                desc    = when { isPlaying -> s.text("audioPause"); ended -> s.text("videoReplay"); else -> s.text("audioPlay") },
                onClick = onPlayPause,
            )
            VideoIconButton(icon = NxIcon.Forward10, desc = s.text("videoSkipForward"), onClick = onSkipForward, size = 30.dp)
            NxText(
                text  = "${formatTime(positionNanos)} / ${formatTime(durationNanos)}",
                color = NxMedia.ink.copy(alpha = 0.9f),
                style = NxType.labelSmall,
            )
            Spacer(Modifier.weight(1f))
            if (showVolume) {
                VideoIconButton(
                    icon    = volumeIconFor(muted, volume),
                    desc    = if (muted) s.text("videoUnmute") else s.text("videoMute"),
                    onClick = onToggleMute,
                    size    = 30.dp,
                )
                MediaSlider(fraction = if (muted) 0f else volume, onChange = onVolume, modifier = Modifier.width(72.dp))
            }
            when (fullscreen) {
                FullscreenControl.Enter ->
                    VideoIconButton(icon = NxIcon.OpenInFull, desc = s.text("videoFullscreen"), onClick = onFullscreen, size = 30.dp)
                FullscreenControl.Exit ->
                    VideoIconButton(icon = NxIcon.CloseFullscreen, desc = s.text("videoExitFullscreen"), onClick = onFullscreen, size = 30.dp)
                FullscreenControl.None -> Unit
            }
        }
    }
}

/**
 * Thin track + draggable handle reporting a 0..1 fraction. Drives both the
 * scrubber (with start/end so the press, the drag and the release are told apart)
 * and the volume bar.
 *
 * [onStart] is the press, [onChange] every move under it, [onEnd] the release.
 * The three are separate because a scrubber wants them to mean different things:
 * the press only moves the thumb, the moves seek roughly to follow the hand, and
 * the release seeks exactly. A control that wants a press to act at once, the
 * volume bar, leaves [onStart] alone and gets [onChange].
 *
 * The callbacks are read through [rememberUpdatedState], as the shared playback
 * scrubber does. The gesture never restarts, and the scrubber's close over the
 * duration: one composed while the player was still opening kept a duration of
 * zero, and dragging did nothing until the controls hid and came back.
 */
@Composable
private fun MediaSlider(
    fraction: Float,
    modifier: Modifier = Modifier,
    onChange: (Float) -> Unit,
    onStart: (Float) -> Unit = onChange,
    onEnd: (Float) -> Unit = {},
) {
    var widthPx by remember { mutableStateOf(1) }
    val start by rememberUpdatedState(onStart)
    val change by rememberUpdatedState(onChange)
    val end by rememberUpdatedState(onEnd)
    Box(
        modifier = modifier
            .height(16.dp)
            .onSizeChanged { widthPx = it.width.coerceAtLeast(1) }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    // Consumed so the picture's play/pause click does not also
                    // fire: a tap on the scrubber is a seek, not a pause.
                    down.consume()
                    var frac = (down.position.x / widthPx).coerceIn(0f, 1f)
                    start(frac)
                    // Every move follows the hand, with no travel threshold in front of
                    // it. One was tried and is the wrong tool: the touch slop is a
                    // finger's, around twenty pixels, so under a pointer a real drag of
                    // ten never registered at all and the release committed the position
                    // of the PRESS instead of where the hand had gone. What that
                    // threshold was guarding against is already answered where it
                    // belongs, in the landing window below: a press seeks nothing now,
                    // so there is no rough landing of its own for the release to mistake
                    // for its own.
                    //
                    // finally: a cancelled drag must still release (commit the seek).
                    try {
                        drag(down.id) { moved ->
                            frac = (moved.position.x / widthPx).coerceIn(0f, 1f)
                            change(frac)
                            moved.consume()
                        }
                    } finally {
                        end(frac)
                    }
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(50)).background(NxMedia.ink.copy(alpha = 0.25f)))
        Box(Modifier.fillMaxWidth(fraction).height(4.dp).clip(RoundedCornerShape(50)).background(NxMedia.ink))
        if (widthPx > 1) {
            val handle: Dp = 10.dp
            val half = with(LocalDensity.current) { handle.toPx() / 2f }
            val xPx = (fraction * widthPx - half).toInt()
            Box(
                Modifier.offset { IntOffset(xPx, 0) }.size(handle).clip(CircleShape).background(NxMedia.ink),
            )
        }
    }
}

@Composable
private fun VideoIconButton(
    icon: IconKey,
    desc: String,
    onClick: () -> Unit,
    size: Dp = 36.dp,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(NxMedia.scrim.copy(alpha = 0.45f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Symbol(icon, contentDescription = desc, tint = NxMedia.ink, modifier = Modifier.size(size * 0.5f))
    }
}

/** Which way the transport's fullscreen control points, if it is there at all. */
private enum class FullscreenControl { None, Enter, Exit }

// Skip step for the +/-10s controls.
private const val SKIP_NANOS = 10_000_000_000L

/** How long a release waits for the player to land before it believes the position anyway. */
private val LANDING_MS = 1_500L

/** How often it asks, which is about a frame. */
private const val LANDING_STEP_MS = 16L

/**
 * Waits until the player reports a position only THIS seek could have produced.
 *
 * Waiting for it to leave [SkinemaPlayer.State.Seeking] is not enough and reads worse than not
 * waiting at all: the state does not turn over the instant the call returns, so the loop saw a
 * player that was not seeking yet, believed it had landed, and took the position from BEFORE the
 * seek. Measured once at a hundred and five seconds wrong, where the fault it was meant to remove
 * is one or two.
 *
 * The window is [LANDING_WINDOW_NANOS] on BOTH sides of what was asked, and both halves are
 * load-bearing. An exact landing is on the frame containing the asked position, which is as often
 * a few milliseconds past it as before it: measured at 1 to 33 ms either way on a thirty frame
 * stream, so a one-sided "at or before" window waits out its own timeout every time. And the
 * window has to be tight, because a drag's last inexact seek can still be in flight when the
 * release lands: a wide one accepted that landing, a keyframe early, and reported it as this
 * seek's. That is the sideways jump a press used to make.
 */
private suspend fun awaitLanding(player: SkinemaPlayer, asked: Long) {
    while (true) {
        if (abs(player.positionNanos() - asked) <= LANDING_WINDOW_NANOS) return
        delay(LANDING_STEP_MS.milliseconds)
    }
}

/**
 * How far from what was asked a landing may be and still be this seek's.
 *
 * A frame and a half at twenty four a second, so it covers one frame at every rate a video
 * arrives at while staying far below the keyframe interval an inexact landing would be out by.
 */
private const val LANDING_WINDOW_NANOS = 60_000_000L

/** How far back the readout may step before it is worth saying so: a frame at any rate is not. */

// How long a still pointer keeps the transport up over a running picture.
private const val CONTROLS_IDLE_MS = 2_500L

private fun volumeIconFor(muted: Boolean, volume: Float): IconKey = when {
    muted || volume <= 0.001f -> NxIcon.VolumeOff
    volume < 0.34f            -> NxIcon.VolumeMute
    volume < 0.67f            -> NxIcon.VolumeDown
    else                      -> NxIcon.VolumeUp
}

private fun formatTime(nanos: Long): String {
    val totalSec = (nanos / 1_000_000_000L).coerceAtLeast(0L)
    return "%d:%02d".format(totalSec / 60, totalSec % 60)
}

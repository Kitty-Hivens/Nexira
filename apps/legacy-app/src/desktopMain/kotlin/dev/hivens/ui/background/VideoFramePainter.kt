package dev.hivens.ui.background

import dev.hivens.themes.api.coloursFromRgba
import dev.hivens.background.api.BackgroundLoopMode
import androidx.compose.runtime.Composable
import dev.hivens.ui.diag.SkinemaGate
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.RememberObserver
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.skiaCanvas
import dev.hivens.skinema.audio.PcmSink
import dev.hivens.skinema.compose.rememberPlayerState
import dev.hivens.skinema.libav.HwAccel
import dev.hivens.skinema.libav.MediaInput
import dev.hivens.skinema.player.VideoPlayer
import dev.hivens.skinema.player.WhenUnwatched
import dev.hivens.skinema.skiko.VideoFrameImage
import dev.hivens.audio.api.AudioLatency
import dev.hivens.audio.api.AudioOutput
import dev.hivens.audio.api.AudioRole
import dev.hivens.audio.api.AudioStream
import dev.hivens.scope.valueOrNull
import dev.hivens.ui.audio.RepeatMode
import dev.hivens.ui.mediaParts
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.jetbrains.skia.Image
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import org.slf4j.LoggerFactory
import java.io.File

private val log = LoggerFactory.getLogger("SkinemaBackground")

/**
 * Draws the current frame of a Skinema [VideoPlayer] as a [Painter], so the
 * background's existing `Image(painter, contentScale, alignment, modifier)`
 * applies every wallpaper setting to video and animated images exactly as it
 * does to a still: [intrinsicSize] reports the displayed frame size for
 * ContentScale/alignment, and [rotationDegrees] is applied at draw time.
 *
 * [frameStamp] is read inside [onDraw] so the pump bumping it invalidates the
 * draw scope -- the same snapshot-read trick VideoSurface uses.
 *
 * [takeFrame] is called exactly once per draw and its result is not kept: the
 * drawing thread's most recent read is the one reference that keeps an image
 * alive past the frame that superseded it, so a second read in the same draw
 * would let the first be closed underneath.
 */
internal class VideoFramePainter(
    private val takeFrame: () -> Image?,
    private val displaySize: Size,
    private val rotationDegrees: Int,
    private val frameStamp: () -> Int,
) : Painter() {

    override val intrinsicSize: Size get() = displaySize

    override fun DrawScope.onDraw() {
        val _ = frameStamp() // snapshot read -- a new frame invalidates this draw
        val image = takeFrame() ?: return
        val w = size.width
        val h = size.height
        drawIntoCanvas { canvas ->
            val nc = canvas.skiaCanvas
            nc.save()
            if (rotationDegrees != 0) nc.rotate(rotationDegrees.toFloat(), w / 2f, h / 2f)
            // The rect the image draws into BEFORE the rotation transform (its
            // storage orientation): the displayed bounds for upright frames,
            // sides swapped around the same center for quarter turns.
            val dst = if (rotationDegrees % 180 == 0)
                Rect.makeWH(w, h)
            else
                Rect.makeXYWH((w - h) / 2f, (h - w) / 2f, h, w)
            nc.drawImageRect(
                image,
                Rect.makeWH(image.width.toFloat(), image.height.toFloat()),
                dst,
                SamplingMode.LINEAR,
                null,
                true,
            )
            nc.restore()
        }
    }
}

/**
 * Where the wallpaper had got to, carried across a re-open.
 *
 * Whether the picture sounds, how it loops and how it decodes are all constructor
 * arguments, so changing any of them rebuilds the player. Without this the
 * wallpaper went back to its first frame every time somebody flipped the sound,
 * which for a switch a person is expected to try is the wrong answer even though
 * re-opening is the right mechanism.
 *
 * The video widget already carries position, volume and play state across the
 * swap it makes going fullscreen, for the same reason. A wallpaper has no volume
 * to carry (the level is applied to the running player) and no play state (it
 * plays), so one number is the whole of it.
 *
 * Held by the file rather than by the player, so a different wallpaper begins at
 * its own beginning instead of at the last one's offset.
 */
private class BackgroundResume {
    @Volatile
    var positionNanos: Long = 0L
}

/**
 * A Skinema player over one wallpaper file, plus the Skia image its frames land
 * in. Both hold resources the JVM will not reclaim on its own -- a decode thread
 * and a pacer thread, native FFmpeg state, one raster image, and a stream on the
 * sound server when the wallpaper is one that sounds -- and all of them are
 * released together in [release].
 *
 * A [RememberObserver] rather than a `DisposableEffect`, because the decode
 * thread starts inside the constructor, i.e. during composition: a composition
 * that is abandoned before it applies never runs its effects, and the player
 * created for it would then be running with nothing left holding a reference to
 * close it. [onAbandoned] is the only callback that covers that.
 */
private class BackgroundVideo(
    file: File,
    loop: Boolean,
    audio: Boolean,
    output: AudioOutput,
    hardware: HwAccel,
    unwatched: WhenUnwatched,
    private val closeScope: CoroutineScope,
) : RememberObserver {

    /**
     * Null when the media natives will not load: a bundle that is missing, or
     * from another FFmpeg line, fails as a [LinkageError] rather than an
     * exception, and this runs during composition, so it used to take the
     * wallpaper down with the window. The caller draws nothing instead, which
     * is what it already does for a file that fails to decode.
     */
    val player: VideoPlayer? = openBackgroundPlayer(file, loop, audio, output, hardware, unwatched)

    private val frames = VideoFrameImage()

    @Volatile
    private var released = false

    /**
     * The frame to draw, null before the first one lands and after release.
     *
     * Called once per draw, from the thread that draws. The reclaim gives back
     * the borrow taken by the previous draw, so the superseded image is freed
     * at the start of this frame rather than at the start of the next one: at
     * 4K that is ~33 MB of native memory held one frame less.
     */
    fun takeFrame(): Image? {
        frames.reclaim()
        return frames.image
    }

    /**
     * Copies a decoded frame into the Skia image. Ignored once released: the
     * pump is cancelled asynchronously, and an update landing after the close
     * would allocate a native image with nothing left to free it.
     */
    fun update(slot: VideoPlayer.FrameSlot) {
        if (!released) frames.update(slot.width, slot.height, slot.rgba)
    }

    override fun onRemembered() = Unit

    override fun onForgotten() = release()

    override fun onAbandoned() = release()

    private fun release() {
        if (released) return
        released = true
        // The Skia image belongs to the thread that draws it, so it goes here and
        // now; the player's close joins a decode thread that may be mid-seek, and
        // waiting for that on the thread painting the next wallpaper is a freeze
        // over a change the user just made.
        frames.close()
        val engine = player ?: return
        closeScope.launch(Dispatchers.IO) { engine.close() }
    }
}

/**
 * Opens a wallpaper's player, and owns its stream until skinema does.
 *
 * The sink is named rather than passed inline, for the reason the music player
 * gives about its own: skinema closes the stream it was handed and can only do
 * that once it has one, so a constructor that throws leaves the stream ours to
 * close. A silent wallpaper asks for no stream at all, which is every wallpaper
 * until somebody turns the sound on.
 */
private fun openBackgroundPlayer(
    file: File,
    loop: Boolean,
    audio: Boolean,
    output: AudioOutput,
    hardware: HwAccel,
    unwatched: WhenUnwatched,
): VideoPlayer? {
    // Relaxed, and named for the file it plays.
    //
    // The depth is the change: a wallpaper is a loop nobody interacts with, so what the short default bought
    // was responsiveness to a seek that never comes, and what it cost was the slack that rides out a late
    // wake. The first seconds of a wallpaper are exactly where that bites, since the stream opens while the
    // decoder starts and the first frames are rasterised. The note beside the music player's own Relaxed used
    // to say the wallpaper keeps the short depth because its sound must stay in step with the picture: that
    // reasoning does not hold, because skinema masters the player's clock on frames the device has PLAYED, so
    // a deeper buffer moves where the clock sits and never parts the two.
    //
    // The name is what the person reads in their own mixer, where two unnamed streams of ours both showed as
    // the launcher and could not be told apart.
    val sink: PcmSink? =
        if (audio) output.open(AudioStream(AudioRole.Video, AudioLatency.Relaxed, file.nameWithoutExtension)) else null
    return try {
        VideoPlayer(input = MediaInput.File(file.toPath()), loop = loop, audio = audio, sink = sink, hardware = hardware, unwatched = unwatched)
    } catch (e: LinkageError) {
        val _ = runCatching { sink?.close() }
        log.error("Background media natives unavailable for {}", file.absolutePath, e)
        null
    }
}

/**
 * Opens [file] as a looping Skinema player and pumps its frames on the Compose
 * frame clock, returning a [VideoFramePainter] once the first frame has decoded
 * (null before that, and on [VideoPlayer.State.Failed], so the caller draws
 * nothing -- the same gate the still path uses while it decodes).
 *
 * Silent unless [audio] says otherwise, which is the wallpaper's own setting and
 * off by default.
 *
 * The player holds a decode thread and native memory; it is released when [file]
 * or a playback setting changes, and when the background leaves the composition.
 */
@Composable
internal fun rememberSkinemaFrame(
    file: File,
    speedMultiplier: Float,
    loopMode: BackgroundLoopMode,
    hardwareDecode: Boolean,
    audio: Boolean,
    audioVolume: Float,
    link: Boolean,
    onAudioVolume: (Float) -> Unit,
    onColours: (List<Int>) -> Unit = {},
): VideoFramePainter? {
    // Skinema disabled by boot recovery -> no animated background (same draw-
    // nothing contract as the decode-failure gate below).
    if (!SkinemaGate.enabled) return null
    // Asked of the contract, which finds its provider itself, so nothing here knows
    // which module answers or whether one does. No provider is the contract's empty
    // output, and a stream it does not open is the decoder's own line: what the
    // provider buys is a mixer row that says Nexira, and losing that must never cost
    // the sound itself.
    val media = mediaParts()
    val output = AudioOutput.found
    // Outlives the player on purpose: it exists to survive the re-open that a
    // constructor argument forces, so it is keyed on the file and on nothing else.
    val resume = remember(file) { BackgroundResume() }
    // Keyed on what the player cannot be told after it is built: the file, the
    // decode policy and whether it carries sound. Those three reach the
    // constructor and nowhere else, so changing one means a new player, and
    // [BackgroundResume] is what keeps the picture where it was across that.
    //
    // The loop mode and the loudness are NOT keys, and for the same reason: both
    // are settable on a running player. Keying on the loop is what this used to
    // do, and skinema's own note on the property names the cost -- a consumer
    // offering a repeat button had to choose between the button and the position.
    val closeScope = media.appScope
    val video = remember(file, hardwareDecode, audio, link) {
        BackgroundVideo(
            file = file,
            // The background loops unless the user pinned it to a single pass.
            loop = loopMode != BackgroundLoopMode.PlayOnce,
            audio = audio,
            output = output,
            // 4K on the CPU is brutal; AUTO offloads to the GPU and falls back
            // to software per file when no device opens.
            hardware = if (hardwareDecode) HwAccel.AUTO else HwAccel.OFF,
            // Freeze stops the clock while nobody takes the picture, which is
            // right for decoration: a minimised window should cost nothing. It is
            // wrong for a track, because minimising would then stop the music. It
            // also removes an ambiguity the link creates, where a gap in the frame
            // pump reads as Paused and is indistinguishable from the real thing now
            // that a real pause freezes the picture too.
            unwatched = if (link) WhenUnwatched.KeepTime else WhenUnwatched.Freeze,
            closeScope = closeScope,
        )
    }
    // No engine means the natives did not load; same draw-nothing contract as
    // the decode-failure gate below.
    val player = video.player ?: return null

    var frameStamp by remember(video) { mutableIntStateOf(0) }
    var displaySize by remember(video) { mutableStateOf<Size?>(null) }

    // The animation-speed slider maps to playback rate; Skinema clamps to
    // [0.5, 4]x internally.
    LaunchedEffect(player, speedMultiplier) { player.setRate(speedMultiplier) }

    // The wall as something that plays, and whether it is what the players are
    // pointed at. Attached whenever it sounds, so a linked wall has a session
    // waiting the instant the link is flipped rather than one frame later;
    // ownership is the narrower question and is asked separately.
    val session = media.wallpaper
    val router = media.router
    DisposableEffect(video, audio) {
        if (audio) {
            session.attach(
                player = player,
                file = file.toPath(),
                volume = audioVolume,
                repeat = repeatOf(loopMode),
                persistVolume = onAudioVolume,
            )
        }
        onDispose { if (audio) session.detach() }
    }
    // Ownership, and nothing else, so the session can be attached and silent at the
    // same time. The wall only owns what it can be heard doing.
    DisposableEffect(router, audio, link) {
        router.setWallpaperOwns(audio && link)
        onDispose { router.setWallpaperOwns(false) }
    }
    // The settings moved, not the transport, so these report rather than write
    // back: the appearance panel already persists, and echoing it would write the
    // same value a second time through a debounce that is still in flight.
    LaunchedEffect(session, audioVolume) { session.reportVolume(audioVolume) }
    LaunchedEffect(session, loopMode) { session.reportRepeat(repeatOf(loopMode)) }

    // A property write rather than a new player, which is what the property exists
    // for. Read on the decode thread at the end of a lap, so a change lands at the
    // next end of stream and never inside one: turning the loop off part way
    // through still finishes the lap, and turning it on still wraps at the end of
    // the one playing.
    LaunchedEffect(player, loopMode) {
        player.loop = loopMode != BackgroundLoopMode.PlayOnce
    }

    // Settable on a running player, which is why it is an effect and not a
    // constructor argument: turning the wallpaper down must not restart its
    // picture. Applied only where there is a pipeline to apply it to.
    LaunchedEffect(player, audio, audioVolume) {
        if (audio) player.setVolume(audioVolume.coerceIn(0f, 1f))
    }

    LaunchedEffect(video) {
        var resumed = false
        var coloursSent = false
        var sampled = 0L
        while (true) {
            val now = withFrameNanos { it }
            // Put the picture back where the previous player left it, once there is
            // a decoder to ask. Zero is a first open on this file, which starts
            // where the file does and needs no seek.
            //
            // Inexact, and the only seek left that is. A wallpaper put back roughly
            // where it was is the whole requirement, so there is nothing to spend a
            // decode forward to the exact frame on. The transport's own seek is
            // exact, and WallpaperSession.seek carries why that took until 0.10.0.
            if (!resumed && player.state != VideoPlayer.State.Opening) {
                resumed = true
                resume.positionNanos.takeIf { it > 0L }?.let { player.seek(it, exact = false) }
            }
            player.acquireFrame()?.let { slot ->
                video.update(slot)
                if (displaySize == null) {
                    val rot = player.rotationDegrees
                    displaySize = if (rot % 180 == 0)
                        Size(slot.width.toFloat(), slot.height.toFloat())
                    else
                        Size(slot.height.toFloat(), slot.width.toFloat())
                }
                // The wallpaper's colours come from the first decoded frame, once.
                if (!coloursSent) {
                    coloursFromRgba(slot.rgba, slot.width, slot.height).takeIf { it.isNotEmpty() }
                        ?.let { coloursSent = true; onColours(it) }
                }
                frameStamp++
            }
            // Read from the pump rather than on the way out. The close is
            // asynchronous and joins a decode thread, so asking a player being torn
            // down where it had got to races the thread that owns the clock. A zero
            // is a player without one yet and is not a position.
            //
            // Once a second, and not once a frame. The question travels from here to the audio clock, to the
            // sink's frame position, to the sound server's own loop, and this pump runs at the screen's rate:
            // on a 200 Hz display that was two hundred round trips a second to the server made from the one
            // thread that also measures, lays out and draws everything. What it is for is putting the
            // wallpaper back roughly where it was, which the seek above is inexact for on purpose, so a
            // sample a second is as good an answer and costs a two hundredth of it.
            if (now - sampled >= POSITION_SAMPLE_NANOS) {
                sampled = now
                player.positionNanos().takeIf { it > 0L }?.let { resume.positionNanos = it }
            }
        }
    }

    val state = rememberPlayerState(player)
    if (state is VideoPlayer.State.Failed) {
        LaunchedEffect(player) { log.error("Background media failed to play: {}", file.absolutePath, state.cause) }
        return null
    }

    val size = displaySize ?: return null
    return remember(video, size) {
        VideoFramePainter(
            takeFrame       = { video.takeFrame() },
            displaySize     = size,
            rotationDegrees = player.rotationDegrees,
            frameStamp      = { frameStamp },
        )
    }
}

/**
 * The wallpaper's loop, as the transport names it.
 *
 * A wallpaper turns the lap or it does not, which is one bit, while a repeat mode
 * has three states because a music queue has an end to wrap. There is no queue
 * here, so [RepeatMode.Queue] has nothing to go round and never appears: a lap that
 * repeats IS the one-entry case that mode already collapses into.
 */
private fun repeatOf(mode: BackgroundLoopMode): RepeatMode =
    if (mode == BackgroundLoopMode.PlayOnce) RepeatMode.Off else RepeatMode.One

/**
 * How often the pump asks the player where it got to, for putting the wallpaper back there next time.
 *
 * A second, because the question reaches the sound server through the audio clock and the pump runs at the
 * screen's refresh rate, and because what it answers is used for an inexact seek.
 */
private const val POSITION_SAMPLE_NANOS = 1_000_000_000L

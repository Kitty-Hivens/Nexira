package dev.hivens.ui.skin3d

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import dev.hivens.ui.render3d.Texture
import dev.hivens.ui.scene3d.Node
import dev.hivens.ui.scene3d.OrthoCamera
import dev.hivens.ui.scene3d.Scene3DState
import dev.hivens.ui.scene3d.Scene3DView
import dev.hivens.ui.scene3d.takesFingers
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.pow
import kotlin.time.Duration.Companion.milliseconds

// Live 3D Minecraft-skin view. Poses the rig from [buildRig] and has the GPU draw it, one ray for each sample of a
// pixel, see [FigureShader]. Where the system runs no such program the same rig goes through Scene3DView and the
// rasterizer on the processor. Drag rotates; the hoisted [SkinViewState] carries the orbit angles and the pose
// playback head, so surfaces can turn the model or play pose animations from outside. Nothing is drawn anew until a
// snapshot input changes: yaw, pitch, or the pose clock.

private const val TWO_PI = (2.0 * PI).toFloat()

// Radians of yaw per millisecond when auto-spinning (~one turn per 11s).
private const val SPIN_RATE = 0.00055f

// Floor on the interval between advances of the spin and the pose clock.
//
// Every advance of either draws the whole window again, whichever draws the figure. Driven straight off the frame
// clock that runs at whatever the panel refreshes at, so the same eleven-second turn costs three and a half times
// more on a 210 Hz display than on a 60 Hz one, for a rotation of a seventh of a degree per frame that no eye
// resolves.
//
// The elapsed time between advances is measured, not assumed, so the figure
// still turns once every eleven seconds -- the same motion, sampled at a rate
// the motion needs instead of the rate the hardware offers.
private const val MIN_ADVANCE_MS = 33L

/** How much of the figure to frame: the whole body, or a head-and-torso bust. */
enum class SkinFraming { Full, Bust }

/**
 * @param skin        the raw skin texture (64x64 / 64x32 legacy / HD multiples).
 * @param interactive when true, drag rotates the model and pauses the auto-spin.
 * @param autoSpin    when true, the model slowly turns while not being dragged.
 * @param framing     [SkinFraming.Bust] zooms to head+torso (grid cards); [Full]
 *                    keeps the whole standing figure (the big preview).
 * @param cape        optional cape texture (64x32 layout or HD/legacy) hung on
 *                    the Body node -- it follows torso posing and the orbit.
 * @param state       hoisted orbit + pose state; pass your own to drive the
 *                    model (SkinViewState.play / animateYawTo) from outside.
 * @param rim         the light along the edge turned away. The figure knows no theme, so the caller says which colour.
 * @param moves       false holds the figure still: no spin, and a pose is there at once. For an interface whose motion
 *                    is turned off, which is the caller's to know.
 * @param zoomable    the wheel brings the figure nearer, towards the pointer, and a double click puts it back.
 * @param margins     the room the figure leaves at the edges at its own size. Zoomed, it uses that room as well.
 * @param kept        a figure that stands still is drawn once into a picture, and the picture is shown until anything
 *                    about it changes. For a shelf of them beside something that moves, since each frame draws the
 *                    whole window again. Not for one under a scale of the caller's, which would stretch the picture.
 * @param floorShade  how dark the shadow on the floor is, none unless asked for. Looked at steeply it shows streaks.
 *
 * The pointer over it is the caller's as well: [SkinViewState.dragging] says when the figure is being turned.
 *
 * Slim/Classic and legacy 64x32 are detected from the texture itself.
 */
@Composable
fun SkinView3D(
    skin: ImageBitmap,
    rim: Color,
    moves: Boolean,
    modifier: Modifier = Modifier,
    interactive: Boolean = true,
    autoSpin: Boolean = true,
    framing: SkinFraming = SkinFraming.Full,
    cape: ImageBitmap? = null,
    state: SkinViewState = rememberSkinViewState(),
    zoomable: Boolean = false,
    margins: PaddingValues = PaddingValues(),
    floorShade: Float = 0f,
    kept: Boolean = false,
) {
    val legacy = remember(skin) { skin.height <= skin.width / 2 }
    val model = remember(skin) { modelOf(skin) }
    val program = remember(skin, cape) { figureProgram(skin, cape) }
    // Only the rasterizer reads texels from here. Read out for every figure, a skin in high definition held the thread
    // that draws for the length of millions of them, and its copy stayed for as long as the figure did.
    val texture = remember(skin) { if (program == null) skin.toTexture() else null }
    // UV rects are in 1x texels; an HD skin (64*k) multiplies them by k.
    val rig = remember(skin) { buildRig(model, legacy, texture, uvScale = skin.width / 64f) }
    val scene = remember(rig) { Scene3DState(rig.root) }

    // Cape node lifecycle: swap the attached node whenever the cape bitmap
    // changes, through scene.update so the draw picks the change up.
    val attachedCape = remember(rig) { arrayOfNulls<Node>(1) }
    LaunchedEffect(rig, cape) {
        scene.update {
            attachedCape[0]?.let { rig.node(BodyPart.Body).detach(it) }
            attachedCape[0] = cape?.let { worn ->
                buildCapeNode(if (program == null) worn.toTexture() else null).also { rig.node(BodyPart.Body).attach(it) }
            }
        }
    }

    // The scene drives its own clock and takes a multiplier: zero stops the spin and makes a retarget snap.
    val motion = if (moves) 1f else 0f
    SideEffect { state.motionMultiplier = motion }

    // A spin nobody is looking at is a spin worth not drawing. The window
    // losing focus does not hide the figure, so this trades a frozen model in
    // a background window for the core the rasterizer would otherwise burn
    // while the user is somewhere else entirely -- on a laptop, for as long as
    // the launcher stays open behind the game.
    val windowFocused = LocalWindowInfo.current.isWindowFocused

    // One frame loop drives both the auto-spin and the pose clock. It exits as
    // soon as nothing needs frames (static settled pose, no spin) and is
    // relaunched by the animationRevision bump of the next play()/setPose() --
    // so a Bust grid card or an idle static hero costs zero per-frame work.
    // The settled checks read state.timeMs inside the effect, not composition,
    // so advancing time never recomposes -- it only invalidates the draw.
    //
    // An auto-spinning view never reaches the settled break, by design: it is
    // always moving. What bounds its cost is the delay below.
    //
    // The delay is what does the work, not a counter inside the frame callback.
    // Asking for a frame is itself a request to draw one: a loop that awaits
    // every frame keeps the compositor's swap cycle running at the panel's rate
    // whether or not the awaited frame changed anything, so skipping the state
    // write inside the callback saves the rasterize and leaves the swap. The
    // loop therefore sleeps first and asks for a frame second -- between two
    // advances Compose is asked for nothing and draws nothing.
    if (motion > 0f && windowFocused) {
        LaunchedEffect(skin, motion, autoSpin, state.animationRevision) {
            if (!autoSpin && state.animator.isSettled(state.timeMs)) return@LaunchedEffect
            var last = withFrameMillis { it }
            while (true) {
                delay(MIN_ADVANCE_MS.milliseconds)
                // Written inside the frame and not after it, so the frame that was asked for is the one that shows
                // the step. Written after, it asked for another, and the window was drawn twice for each.
                withFrameMillis { now ->
                    val delta = now - last
                    last = now
                    if (autoSpin && !state.dragging) {
                        state.yaw = (state.yaw + delta * SPIN_RATE * motion) % TWO_PI
                    }
                    if (!state.animator.isSettled(state.timeMs)) {
                        state.timeMs += (delta * motion).toLong()
                    }
                }
                if (!autoSpin && state.animator.isSettled(state.timeMs)) break
            }
        }
    }

    val held = if (interactive) modifier.takesFingers() else modifier
    val gestureModifier = if (interactive) {
        Modifier.pointerInput(state) {
            detectDragGestures(
                onDragStart = { state.dragging = true },
                onDragEnd = { state.dragging = false },
                onDragCancel = { state.dragging = false },
            ) { change, drag ->
                change.consume()
                state.yaw = (state.yaw + drag.x * 0.01f) % TWO_PI
                state.pitch += -drag.y * 0.01f
            }
        }
    } else {
        Modifier
    }

    // Full: figure spans ~33 model units tall / ~18 wide once limbs
    // rotate in; fit to the smaller axis with margin so it never
    // clips. Bust: zoom in and drop the origin near the bottom so
    // head+torso fill it and the legs fall off below.
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    fun roomIn(w: Float, h: Float): Rect = with(density) {
        Rect(
            margins.calculateLeftPadding(direction).toPx(), margins.calculateTopPadding().toPx(),
            w - margins.calculateRightPadding(direction).toPx(), h - margins.calculateBottomPadding().toPx(),
        )
    }
    fun middleIn(w: Float, h: Float): Offset = roomIn(w, h).let { room ->
        Offset(room.center.x, if (framing == SkinFraming.Full) room.center.y else room.top + room.height * 0.80f)
    }
    fun cameraIn(w: Float, h: Float): OrthoCamera {
        val room = roomIn(w, h)
        val scale = if (framing == SkinFraming.Full) minOf(room.height / 42f, room.width / 22f) else minOf(room.height / 24f, room.width / 18f)
        val middle = middleIn(w, h) + state.shift
        return OrthoCamera(state.yaw, state.pitch, scale * state.zoom, middle.x, middle.y)
    }

    var size by remember { mutableStateOf(IntSize.Zero) }
    val zooming = if (!zoomable) Modifier else Modifier
        .onSizeChanged { size = it }
        .pointerInput(state) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent()
                    if (event.type != PointerEventType.Scroll) continue
                    val wheel = event.changes.firstOrNull() ?: continue
                    state.zoomBy(WHEEL_STEP.pow(-wheel.scrollDelta.y), wheel.position)
                    wheel.consume()
                }
            }
        }
        .pointerInput(state) { detectTapGestures(onDoubleTap = { state.zoomOut() }) }
    if (zoomable) LaunchedEffect(state, state.gliding != 0f) {
        while (state.gliding != 0f) withFrameMillis {
            val step = if (abs(state.gliding) < GLIDE_ENDS) state.gliding else state.gliding * GLIDE
            state.glide(step, middleIn(size.width.toFloat(), size.height.toFloat()))
        }
    }

    // Read here so a snap redraws. A snap moves the animator, which is not
    // snapshot state, and leaves the clock where it was, so with motion off
    // nothing the draw read had changed and the new pose waited for a drag
    // or a resize to appear.
    fun pose() {
        state.animationRevision
        rig.apply(state.animator.poseAt(state.timeMs))
    }

    if (program != null) {
        DisposableEffect(program) { onDispose(program::close) }
        val figure = remember(rig) { Figure(rig, model, legacy, skin.width / 64f) }
        val uniforms = remember { FigureUniforms() }
        // Writes into [into] how the figure stands in a view of [width] by [height], and answers with what it covers.
        fun stand(into: FigureUniforms, width: Float, height: Float): Rect {
            pose()
            into.rim.let { it[0] = rim.red; it[1] = rim.green; it[2] = rim.blue; it[3] = RIM_STRENGTH }
            into.floorShade = floorShade
            val camera = cameraIn(width, height)
            into.frameOf(camera, width, height)
            return figure.place(camera, attachedCape[0], cape?.let { capeUvScale(it.width) } ?: 1f, into)
                .intersect(Rect(0f, 0f, width, height))
        }
        fun standing(size: IntSize) = Standing(
            state.yaw, state.pitch, state.zoom, state.shift, state.timeMs, state.animationRevision, scene.revision, rim, floorShade, size,
        )
        var room by remember { mutableStateOf(IntSize.Zero) }
        val still = remember(program) { mutableStateOf<StillFigure?>(null) }
        if (kept) {
            LaunchedEffect(program, rig, rim, floorShade, margins, density, framing) {
                snapshotFlow { standing(room) }.collectLatest { now ->
                    delay(STILL_AFTER_MS.milliseconds)
                    if (now.size == IntSize.Zero || still.value?.of == now) return@collectLatest
                    val own = FigureUniforms()
                    val covered = stand(own, now.size.width.toFloat(), now.size.height.toFloat())
                    if (covered.isEmpty) return@collectLatest
                    val picture = withContext(Dispatchers.Default) { figurePicture(skin, cape, covered.roundOut(), own) } ?: return@collectLatest
                    still.value?.picture?.letGo()
                    still.value = StillFigure(now, picture, covered.roundOut().topLeft)
                }
            }
        }
        DisposableEffect(still) { onDispose { still.value?.picture?.letGo() } }
        Box(
            held.then(if (kept) Modifier.onSizeChanged { room = it } else Modifier).then(zooming).then(gestureModifier).drawBehind {
                val shown = still.value?.takeIf { kept && it.of == standing(IntSize(this.size.width.toInt(), this.size.height.toInt())) }
                state.pictured = shown != null
                if (shown != null) {
                    drawImage(shown.picture, Offset(shown.at.x.toFloat(), shown.at.y.toFloat()))
                } else {
                    scene.revision
                    val area = stand(uniforms, this.size.width, this.size.height)
                    if (!area.isEmpty) program.draw(drawContext.canvas, area, uniforms)
                }
            },
        )
        return
    }

    // Where the system runs no shader of ours the figure is rasterized on the processor. The scene host draws and
    // SkinViewState stays the single orbit/pose source of truth, so the built-in scene camera controls are off and
    // the camera reads this state instead (snapshot reads inside cameraFor/prepareFrame invalidate the draw like any
    // other).
    Scene3DView(
        state = scene,
        modifier = held.then(zooming).then(gestureModifier),
        interactive = false,
        prepareFrame = ::pose,
        cameraFor = { w, h -> cameraIn(w.toFloat(), h.toFloat()) },
    )
}

/** Everything the look of a figure hangs on. Two that are equal are drawn alike. */
private data class Standing(
    val yaw: Float, val pitch: Float, val zoom: Float, val shift: Offset, val timeMs: Long, val played: Int,
    val scene: Int, val rim: Color, val floorShade: Float, val size: IntSize,
)

/** A [picture] of a figure that stood as [of] says, with its corner [at] a place of the view. */
private class StillFigure(val of: Standing, val picture: ImageBitmap, val at: IntOffset)

/** How long nothing about a figure has to change before it is worth a picture. */
private const val STILL_AFTER_MS = 250L

private fun Rect.roundOut() = IntRect(floor(left).toInt(), floor(top).toInt(), ceil(right).toInt(), ceil(bottom).toInt())

/** How strongly the theme's own colour lights the edge turned away. */
private const val RIM_STRENGTH = 0.9f

/** How much nearer one notch of the wheel brings the figure. */
private const val WHEEL_STEP = 1.18f

/** The share of what is left to zoom by that one frame takes, and where the rest is taken at once. */
private const val GLIDE = 0.22f
private const val GLIDE_ENDS = 0.004f

/** The model [skin] is drawn for, by [guessModel]. The few texels it asks about are read alone, not the whole picture. */
internal fun modelOf(skin: ImageBitmap): SkinModel = guessModel(skin.width, skin.height) { x, y ->
    (skin.toPixelMap(startX = x, startY = y, width = 1, height = 1)[0, 0].alpha * 255f).toInt()
}

// Straight-ARGB copy for the rasterizer's per-texel sampling. Built via
// Color.toArgb (so channel order / premultiply match), not the raw PixelMap
// buffer whose layout is the bitmap's native format.
private fun ImageBitmap.toTexture(): Texture {
    val pm = toPixelMap()
    val arr = IntArray(pm.width * pm.height)
    var i = 0
    for (y in 0 until pm.height) for (x in 0 until pm.width) arr[i++] = pm[x, y].toArgb()
    return Texture(arr, pm.width, pm.height)
}

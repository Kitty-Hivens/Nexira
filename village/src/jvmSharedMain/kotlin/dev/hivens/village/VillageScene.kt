package dev.hivens.village

import dev.hivens.pixelart.PixelGrid
import dev.hivens.pixelart.imageOf
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import dev.hivens.background.api.BackgroundFrame
import dev.hivens.pixelart.artHash
import dev.hivens.sound.api.LocalSoundOut
import dev.hivens.sound.api.SoundOut
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.withContext
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random
import kotlin.time.Duration.Companion.seconds

/** Art pixels painted beyond each side of the window, so the layers have somewhere to shift to under the pointer. */
private const val MARGIN = 6

/** The scene steps and draws at most this often: thirty times a second, with a little slack for the display's clock. */
private const val FRAME_NANOS = 30_000_000L

/** How far each ground layer shifts, in art pixels, with the pointer at the window's edge. */
private val PARALLAX = intArrayOf(1, 2, 4)

/**
 * The village drawn live behind a window: the painted layers for the light of the moment, painted again off the
 * drawing thread as the sun or the moon moves, and over them a small world that runs every frame: snow that falls,
 * lands and piles up, wind, smoke, someone walking, birds. The ground's layers lean apart a few art pixels as the
 * pointer crosses the window, and the pointer stirs the air. Holds still while [frame] asks it to, drawing one frame.
 */
@Composable
internal fun VillageScene(frame: BackgroundFrame, modifier: Modifier, stage: Stage = remember { Stage() }, clock: () -> LocalDateTime = LocalDateTime::now) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        val widthPx = constraints.maxWidth
        val heightPx = constraints.maxHeight
        if (widthPx <= 0 || heightPx <= 0) return@BoxWithConstraints
        val scale = PixelGrid.scaleFor(heightPx)
        val artWidth = ceil(widthPx / scale.toFloat()).toInt() + MARGIN * 2
        val artHeight = ceil(heightPx / scale.toFloat()).toInt()

        var ticked by remember { mutableStateOf(Light.at(clock())) }
        LaunchedEffect(frame.still) {
            if (frame.still) return@LaunchedEffect
            while (true) {
                delay(30.seconds)
                ticked = Light.at(clock())
            }
        }
        // The sun or the moon taken in hand: the moment it is held at, or returning from, instead of the clock's.
        var held by remember { mutableStateOf<LocalDateTime?>(null) }
        var letGo by remember { mutableStateOf<LocalDateTime?>(null) }
        val light = held?.let { Light.at(it) } ?: ticked
        val lightNow by rememberUpdatedState(light)
        LaunchedEffect(letGo, frame.still) {
            val from = letGo ?: return@LaunchedEffect
            if (frame.still) { held = null; letGo = null; return@LaunchedEffect }
            // Back to the clock, easing out, the way a thing let go settles.
            animate(0f, 1f, animationSpec = tween(RETURN_MILLIS, easing = FastOutSlowInEasing)) { share, _ ->
                held = between(from, clock(), share)
            }
            ticked = Light.at(clock())
            held = null
            letGo = null
        }
        // Painted again only when the light moved by something an art pixel can show. The painting runs off the drawing
        // thread one at a time, always for the latest light asked for, so a sun dragged fast skips the moments between.
        val key = PaintKey(artWidth, artHeight, (light.bodyX * artWidth).roundToInt(), (light.bodyY * artHeight).roundToInt(),
            (light.phase * 40).roundToInt(), light.moon, light.winter, light.festive, (light.moonPhase * 16).toInt())
        val wanted = remember { MutableStateFlow<Pair<PaintKey, Light>?>(null) }
        SideEffect { if (wanted.value?.first != key) wanted.value = key to light }
        var painted by remember { mutableStateOf<Painted?>(null) }
        LaunchedEffect(wanted) {
            wanted.filterNotNull().conflate().collect { (k, l) ->
                painted = withContext(Dispatchers.Default) { Painted(VillageArt(k.width, k.height, l).paint(), l) }
            }
        }
        val scene = painted?.takeIf { it.layers.width == artWidth && it.layers.height == artHeight } ?: return@BoxWithConstraints
        // The world outlives a repainting of the light: the snow that has piled up stays. Only a new shape of the
        // ground, a new size or a new season, starts it again.
        val world = remember(artWidth, artHeight, scene.light.winter, scene.light.festive) { World(scene.layers, scene.light) }
        val worldNow by rememberUpdatedState(world)
        SideEffect {
            world.repaint(scene.layers, scene.light)
            stage.scene = scene
            stage.world = world
            stage.scale = scale
        }
        var time by stage.time
        var lean by remember { mutableFloatStateOf(0f) }
        // The scene's sounds, where there is an output to hear them and the scene moves.
        val out = LocalSoundOut.current
        val sounds = remember(out, frame.still) { if (frame.still || out === SoundOut.Silent) null else SceneSounds(out) }
        DisposableEffect(sounds) { onDispose { sounds?.close() } }
        LaunchedEffect(sounds) { sounds?.let { withContext(Dispatchers.Default) { it.prepare() } } }
        val listening by rememberUpdatedState(sounds)
        LaunchedEffect(world, frame.still) {
            if (frame.still) return@LaunchedEffect
            var last = -1L
            var before: Offset? = null
            while (true) {
                withFrameNanos { now ->
                    // Thirty steps a second are plenty for art that moves a whole art pixel at a time, and half the work
                    // of sixty for something that only sits behind the window.
                    if (last >= 0 && now - last < FRAME_NANOS) return@withFrameNanos
                    if (last >= 0) {
                        val dt = ((now - last) / 1e9f).coerceAtMost(0.1f)
                        val share = frame.pointer()
                        val at = Offset(MARGIN + share.x * (artWidth - MARGIN * 2), share.y * artHeight)
                        val moved = before?.let { (at - it) / dt } ?: Offset.Zero
                        before = at
                        // The interface's ledges in art pixels, for the nearest snow to settle on.
                        world.snow?.ledges(frame.ledges().map { l ->
                            SnowSim.Ledge(l.id, floor(l.bounds.left / scale).toInt() + MARGIN, ceil(l.bounds.right / scale).toInt() + MARGIN, (l.bounds.top / scale).roundToInt())
                        })
                        world.step(dt, SnowSim.Pointer(at.x, at.y, moved.x, moved.y), clock())
                        val ear = listening
                        if (ear != null) ear.hear(world, artWidth, lightNow.dark, dt) else world.forgetHeard()
                        // The lean follows the pointer with a little lag, as a head turning would.
                        lean += ((share.x - 0.5f) * 2f - lean) * min(1f, dt * 2.5f)
                        time += dt
                    }
                    last = now
                }
            }
        }
        // The scene is drawn as the games of its kind draw: at its own small size, one art pixel to a pixel, then laid
        // on the window scaled up. A frame costs a few hundred thousand pixels, not the window's millions. The sky and
        // each ground layer are images of their own, so a layer leaning with the pointer moves by screen pixels, smoothly,
        // while every art pixel stays whole and sharp.
        val planes = remember(artWidth, artHeight) { Planes(artWidth, artHeight) }
        val artScope = remember { CanvasDrawScope() }
        Canvas(
            Modifier.fillMaxSize().pointerInput(artWidth, artHeight, scale) {
                awaitEachGesture {
                    // On the last pass: the interface over the scene hands its bare presses down to it, the ones on its
                    // buttons as well, and only a press none of them took by then is the scene's.
                    val down = awaitFirstDown(requireUnconsumed = true, pass = PointerEventPass.Final)
                    val at = lightNow
                    val bodyX = (at.bodyX * artWidth - MARGIN) * scale
                    val bodyY = at.bodyY * artHeight * scale
                    if (hypot(down.position.x - bodyX, down.position.y - bodyY) > GRAB_REACH * scale) {
                        // Not the sun or the moon: a press on the campfire throws a log on it.
                        val world = worldNow
                        val fire = world.fire
                        if (fire != null) {
                            val fireX = (fire.x - MARGIN - lean * PARALLAX[Depth.MID] + 0.5f) * scale
                            val fireY = (fire.ground - 5f) * scale
                            if (abs(down.position.x - fireX) <= 6f * scale && abs(down.position.y - fireY) <= 8f * scale) {
                                down.consume()
                                fire.feed()
                                return@awaitEachGesture
                            }
                        }
                        // Anywhere else in winter a press makes a snowball in the hand, and letting go throws it the way
                        // the pointer was going, or drops it where it stopped.
                        fun art(at: Offset) = Offset(at.x / scale + MARGIN + lean * PARALLAX[Depth.MID], at.y / scale)
                        val ball = world.scoop(art(down.position)) ?: return@awaitEachGesture
                        down.consume()
                        val tracker = VelocityTracker()
                        tracker.addPosition(down.uptimeMillis, down.position)
                        drag(down.id) { change ->
                            change.consume()
                            tracker.addPosition(change.uptimeMillis, change.position)
                            val at = art(change.position)
                            ball.x = at.x
                            ball.y = at.y
                        }
                        val going = tracker.calculateVelocity()
                        world.throwBall(ball, going.x / scale * THROW_SHARE, going.y / scale * THROW_SHARE)
                        return@awaitEachGesture
                    }
                    down.consume()
                    letGo = null
                    val moon = at.moon
                    held = momentAt(down.position.x / scale + MARGIN, artWidth, moon, clock())
                    drag(down.id) { change ->
                        change.consume()
                        held = momentAt(change.position.x / scale + MARGIN, artWidth, moon, clock())
                    }
                    letGo = held
                }
            },
        ) {
            val leaning = (if (frame.still) (frame.pointer().x - 0.5f) * 2f else lean).coerceIn(-1f, 1f)
            val skySize = Size(planes.sky.width.toFloat(), planes.sky.height.toFloat())
            artScope.draw(this, layoutDirection, planes.skyCanvas, skySize) { sky(scene, world, time) }
            drawImage(planes.sky, dstSize = IntSize(planes.sky.width * scale, planes.sky.height * scale), filterQuality = FilterQuality.None)
            for (depth in Depth.FAR..Depth.NEAR) {
                val image = planes.ground[depth]
                val shift = leaning * PARALLAX[depth]
                artScope.draw(this, layoutDirection, planes.groundCanvas[depth], Size(image.width.toFloat(), image.height.toFloat())) {
                    ground(depth, scene, world, time, shift)
                }
                // The layer's margin hangs off the window's left, less or more of it as the layer leans.
                val left = ((-MARGIN - shift) * scale).roundToInt()
                drawImage(image, dstOffset = IntOffset(left, 0), dstSize = IntSize(image.width * scale, image.height * scale), filterQuality = FilterQuality.None)
            }
            // A burst lights the whole scene in its colour for a moment.
            world.fireworks?.let { f -> if (f.flash > 0.02f) drawRect(Color(f.flashColour), alpha = f.flash * 0.10f) }
            // With a layer in front of the interface the nearest snow falls there, in front of it, and otherwise here.
            if (!stage.overlaid) world.snow?.let { snow ->
                val near = snow.flakes.filter { it.depth == Depth.NEAR }.map { Offset((it.x.toInt() - MARGIN + 1f) * scale, (it.y.toInt() + 1f) * scale) }
                if (near.isNotEmpty()) drawPoints(near, PointMode.Points, SNOW, strokeWidth = scale * 2f, cap = StrokeCap.Square, alpha = 0.9f)
            }
        }
    }
}

/** The art-sized images the scene is drawn into each frame: the sky as wide as the window, and each ground layer with its margins. */
private class Planes(width: Int, height: Int) {
    val sky = ImageBitmap(width - MARGIN * 2, height)
    val skyCanvas = Canvas(sky)
    val ground = List(3) { ImageBitmap(width, height) }
    val groundCanvas = ground.map { Canvas(it) }
}

/** How far from the sun or the moon a press still takes hold of it, in art pixels. */
private const val GRAB_REACH = 16f

/** How much of the pointer's speed, in art pixels a second, a snowball leaves the hand with. */
private const val THROW_SHARE = 0.35f

/** How long the sun or the moon takes to settle back to the clock once let go. */
private const val RETURN_MILLIS = 2600

/**
 * The moment at which the sun, or the moon if [moon], stands over art column [x] of a painting [width] wide, on the
 * day or the night [now] is in. The inverse of where [Light.at] puts them: across the frame from rising to setting.
 */
internal fun momentAt(x: Float, width: Int, moon: Boolean, now: LocalDateTime): LocalDateTime {
    val across = ((x / width - 0.08f) / 0.84f).coerceIn(0.01f, 0.99f)
    val minutes = if (moon) (20 * 60 + across * 10 * 60).toLong() else (6 * 60 + across * 14 * 60).toLong()
    // The night that is on began the evening before, if it is past midnight.
    val day = if (moon && now.hour < 6) now.toLocalDate().minusDays(1) else now.toLocalDate()
    return day.atStartOfDay().plusMinutes(minutes)
}

/** The moment [share] of the way from [from] to [to]. */
private fun between(from: LocalDateTime, to: LocalDateTime, share: Float): LocalDateTime {
    val seconds = ChronoUnit.SECONDS.between(from, to)
    return from.plusSeconds((seconds * share).toLong())
}

/** What the scene is painted again for. */
private data class PaintKey(
    val width: Int,
    val height: Int,
    val x: Int,
    val y: Int,
    val phase: Int,
    val moon: Boolean,
    val winter: Boolean,
    val festive: Boolean,
    val moonPhase: Int,
)

/** The painted layers as images, made once per painting, with the light they were painted in. */
internal class Painted(val layers: VillageLayers, val light: Light) {
    val sky: ImageBitmap = imageOf(layers.sky, layers.width, layers.height)
    val aurora: ImageBitmap? = layers.aurora?.let { imageOf(it, layers.width, layers.height) }
    val clouds: ImageBitmap = imageOf(layers.clouds, layers.width, layers.height)
    val ground: List<ImageBitmap> = listOf(layers.far, layers.mid, layers.near).map { imageOf(it, layers.width, layers.height) }
    val cloudShade: ImageBitmap = imageOf(layers.cloudShade, layers.width, layers.height)
}

/** One art pixel at [x], [y] of the plane being drawn, [offset] columns along. */
private fun DrawScope.pixel(x: Float, y: Float, colour: Color, alpha: Float = 1f, offset: Int = 0) =
    drawRect(colour, Offset((x.toInt() + offset).toFloat(), y.toInt().toFloat()), Size(1f, 1f), alpha.coerceIn(0f, 1f))

/** Many single art pixels of one colour in one call: Skia draws a batch of points far faster than a rectangle each. */
private fun DrawScope.points(at: List<Offset>, colour: Color, alpha: Float, size: Int = 1) {
    if (at.isNotEmpty()) drawPoints(at, PointMode.Points, colour, strokeWidth = size.toFloat(), cap = StrokeCap.Square, alpha = alpha)
}

/** The falling flakes of [depth], [offset] columns along, as points at their pixels' middles. */
private fun SnowSim.flakesOf(depth: Int, offset: Int): List<Offset> = flakes.filter { it.depth == depth }.map { Offset(it.x.toInt() + offset + 0.5f, it.y.toInt() + 0.5f) }

/**
 * The sky plane, as wide as the window: the sky and its stars, the aurora, a shooting star, birds, the drifting clouds,
 * the farthest snow, and fireworks going up behind the hills.
 */
private fun DrawScope.sky(scene: Painted, world: World, time: Float) {
    val layers = scene.layers
    val full = IntSize(layers.width, layers.height)
    fun image(image: ImageBitmap, x: Int = -MARGIN, alpha: Float = 1f) =
        drawImage(image, dstOffset = IntOffset(x, 0), dstSize = full, alpha = alpha, filterQuality = FilterQuality.None)
    fun pixel(x: Float, y: Float, colour: Color, alpha: Float = 1f) = pixel(x, y, colour, alpha, -MARGIN)

    image(scene.sky)
    layers.stars.forEachIndexed { i, star ->
        val twinkle = 0.5f + 0.5f * sin(time * (1.3f + i % 5 * 0.4f) + i)
        pixel(star.x.toFloat(), star.y.toFloat(), STAR, twinkle * 0.8f)
    }
    scene.aurora?.let { image(it, alpha = 0.72f + 0.28f * sin(time * 0.45f)) }
    world.meteor?.let { m ->
        // A bright head and a tail along its way, both fading as it burns out.
        val fade = 1f - m.age / m.life
        val length = 10
        for (k in 0..length) {
            val back = k / 60f
            pixel(m.x - m.vx * back, m.y - m.vy * back, STAR, fade * (1f - k / (length + 1f)))
        }
    }
    world.birds.forEach { bird ->
        // Two frames of wing: up in a shallow V, then level.
        val up = sin(time * 9f + bird.phase) > 0f
        val wing = if (up) 1f else 0f
        pixel(bird.x, bird.y, BIRD)
        pixel(bird.x - 1, bird.y + wing, BIRD)
        pixel(bird.x + 1, bird.y + wing, BIRD)
        if (up) { pixel(bird.x - 2, bird.y + 1, BIRD, 0.6f); pixel(bird.x + 2, bird.y + 1, BIRD, 0.6f) }
    }
    // The clouds drift left to right and come round again.
    val drift = (time * CLOUD_SPEED) % layers.width
    image(scene.clouds, x = -MARGIN + drift.toInt())
    image(scene.clouds, x = -MARGIN + drift.toInt() - layers.width)
    // Far snow falls behind the far hills.
    world.snow?.let { points(it.flakesOf(Depth.FAR, -MARGIN), SNOW, 0.4f) }
    // Fireworks go up from behind the village, so the hills stand in front of where they rise.
    world.fireworks?.let { fireworks(it, time) }
}

/**
 * One ground plane, [depth], in its own columns, margins and all, with what lives on it: lying snow, lit windows,
 * smoke, the walker and the campfire on the middle one, the torches and fireflies on the near one, the glints of its
 * snow, the grains blown about over it, and the shade of the clouds drifting over it, held still against the sky however
 * far the plane leans ([lean], in art pixels).
 */
private fun DrawScope.ground(depth: Int, scene: Painted, world: World, time: Float, lean: Float) {
    val layers = scene.layers
    val light = scene.light
    val snow = world.snow
    val full = IntSize(layers.width, layers.height)
    drawRect(Color.Black, size = size, blendMode = BlendMode.Clear)
    drawImage(scene.ground[depth], dstSize = full, filterQuality = FilterQuality.None)
    fun lying() {
        val lying = snow?.pack?.get(depth) ?: return
        val tops = if (depth == Depth.MID) layers.midTops else layers.nearTops
        val surface = ArrayList<Offset>()
        val beneath = ArrayList<Offset>()
        for (x in lying.indices) {
            val deep = lying[x]
            if (deep < 0.15f) continue
            // A part of a pixel shows as the pixel or not by a fixed pattern, so the surface does not shimmer.
            val rows = deep.toInt() + (if (deep % 1f > ((x * 5) % 4) / 4f + 0.12f) 1 else 0)
            if (rows <= 0) continue
            surface += Offset(x + 0.5f, tops[x] - rows + 0.5f)
            for (k in 1 until rows) beneath += Offset(x + 0.5f, tops[x] - rows + k + 0.5f)
        }
        points(beneath, Color(layers.settledSnow), 1f)
        points(surface, Color(layers.freshSnow), 1f)
    }
    val put: (Float, Float, Color, Float) -> Unit = { x, y, c, a -> pixel(x, y, c, a) }
    when (depth) {
        Depth.MID -> {
            lying()
            layers.windows.forEachIndexed { i, w ->
                val flicker = 0.10f * (0.5f + 0.5f * sin(time * 2.1f + i * 1.7f)) * (0.5f + 0.5f * sin(time * 0.7f + i))
                for (gx in 0..1) for (gy in 0..1) pixel((w.x + gx).toFloat(), (w.y + gy).toFloat(), EMBER, flicker)
            }
            world.smoke.forEach { puff -> pixel(puff.x, puff.y, SMOKE, (1f - puff.age / SMOKE_LIFE) * 0.55f) }
            world.openDoor?.let { d -> openDoor(d, light.dark, put) }
            world.walker?.let { w -> if (!w.inside) walker(w, light, time, put) }
            world.fire?.let { f -> campfire(f, light, time, put) }
            world.snowballs.forEach { b -> snowball(b, put) }
            snow?.let { points(it.flakesOf(Depth.MID, 0), SNOW, 0.8f) }
        }
        Depth.NEAR -> {
            lying()
            layers.torches.forEachIndexed { i, t -> pixel(t.x.toFloat(), (t.y - 1).toFloat(), FLAME, 0.4f + 0.6f * (0.5f + 0.5f * sin(time * 9f + i * 2f))) }
            world.fireflies.forEach { fly -> pixel(fly.x, fly.y, FIREFLY, 0.25f + 0.75f * (0.5f + 0.5f * sin(time * fly.speed + fly.phase))) }
        }
    }
    layers.glints.forEachIndexed { i, g ->
        if (g.depth != depth) return@forEachIndexed
        // Each glint flashes now and then, briefly, the way snow catches the light, on top of whatever has fallen since.
        val flash = max(0f, sin(time * (0.7f + i % 7 * 0.13f) + i * 2.3f)).pow(12)
        val buried = snow?.pack?.get(g.depth)?.get(g.x) ?: 0f
        if (flash > 0.02f) pixel(g.x.toFloat(), g.y - buried, if (light.moon) GLINT_MOON else GLINT, flash)
    }
    snow?.grains?.forEach { grain -> if (grain.depth == depth) pixel(grain.x, grain.y, SNOW, (1f - grain.age / grain.life) * 0.75f) }
    // The clouds' shade lands on what is drawn on the plane alone.
    val shadeStrength = (light.day * 1.4f - 0.2f).coerceIn(0f, 1f) * 0.24f
    if (shadeStrength > 0f) {
        val at = ((time * CLOUD_SPEED) % layers.width).toInt() + lean.roundToInt()
        for (x in intArrayOf(at, at - layers.width)) {
            drawImage(scene.cloudShade, dstOffset = IntOffset(x, 0), dstSize = full, alpha = shadeStrength, blendMode = BlendMode.SrcAtop, filterQuality = FilterQuality.None)
        }
    }
}

/**
 * What the village shares between the scene behind the interface and the layer in front of it: the painting, the
 * world running on it, its clock and its scale, and whether the layer in front is shown.
 */
internal class Stage {
    var scene: Painted? by mutableStateOf(null)
    var world: World? by mutableStateOf(null)
    val time = mutableFloatStateOf(0f)
    var scale: Int = 1
    var overlaid: Boolean by mutableStateOf(false)
}

/**
 * The village's layer in front of the interface: the nearest falling snow, the snow lying on the interface's ledges,
 * and what drops off them. Drawn at the art's size and scaled up as the scene is, taking no input.
 */
@Composable
internal fun VillageOverlay(modifier: Modifier, stage: Stage) {
    DisposableEffect(stage) {
        stage.overlaid = true
        onDispose { stage.overlaid = false }
    }
    val scene = stage.scene ?: return
    val world = stage.world ?: return
    val snow = world.snow ?: return
    val layers = scene.layers
    val art = remember(layers.width, layers.height) { ImageBitmap(layers.width - MARGIN * 2, layers.height) }
    val artCanvas = remember(art) { Canvas(art) }
    val artScope = remember { CanvasDrawScope() }
    Canvas(modifier.fillMaxSize()) {
        // Read here, so the layer is drawn again at every step of the world.
        val time by stage.time
        val scale = stage.scale
        artScope.draw(this, layoutDirection, artCanvas, Size(art.width.toFloat(), art.height.toFloat())) {
            drawRect(Color.Black, size = size, blendMode = BlendMode.Clear)
            over(scene, snow, time)
        }
        drawImage(art, dstSize = IntSize(art.width * scale, art.height * scale), filterQuality = FilterQuality.None)
    }
}

/** The layer in front, drawn one art pixel to a pixel. */
private fun DrawScope.over(scene: Painted, snow: SnowSim, time: Float) {
    // Snow on the interface stands in front of the scene, nearer the eye and in the interface's own light, so at dusk
    // and at night it keeps more of its white than the snow on the hills, or it would vanish into the panels.
    val fresh = lerp(Color(scene.layers.freshSnow), LEDGE_SNOW, 0.5f)
    val settled = lerp(Color(scene.layers.settledSnow), LEDGE_SNOW_SETTLED, 0.5f)
    val beneath = ArrayList<Offset>()
    val surface = ArrayList<Offset>()
    val contour = ArrayList<Offset>()
    for (lying in snow.onLedges.values) {
        val heights = IntArray(lying.snow.size) { i ->
            val deep = lying.snow[i]
            if (deep < 0.15f) 0 else deep.toInt() + (if (deep % 1f > (((lying.x0 + i) * 5) % 4) / 4f + 0.12f) 1 else 0)
        }
        for (i in heights.indices) {
            val rows = heights[i]
            if (rows <= 0) continue
            val x = lying.x0 + i - MARGIN + 0.5f
            surface += Offset(x, lying.y - rows + 0.5f)
            for (k in 1 until rows) beneath += Offset(x, lying.y - rows + k + 0.5f)
            // A cool line round the heap, the way pixel art outlines a sprite, so it reads on white as on dark: along
            // its top, and down whatever side stands above its neighbour.
            contour += Offset(x, lying.y - rows - 0.5f)
            val left = heights.getOrElse(i - 1) { 0 }
            val right = heights.getOrElse(i + 1) { 0 }
            for (k in left until rows) contour += Offset(x - 1f, lying.y - k - 0.5f)
            for (k in right until rows) contour += Offset(x + 1f, lying.y - k - 0.5f)
        }
    }
    if (contour.isNotEmpty()) drawPoints(contour, PointMode.Points, LEDGE_SNOW_LINE, strokeWidth = 1f, cap = StrokeCap.Square, alpha = 0.55f)
    if (beneath.isNotEmpty()) drawPoints(beneath, PointMode.Points, settled, strokeWidth = 1f, cap = StrokeCap.Square)
    if (surface.isNotEmpty()) drawPoints(surface, PointMode.Points, fresh, strokeWidth = 1f, cap = StrokeCap.Square)
    val near = snow.flakes.filter { it.depth == Depth.NEAR }.map { Offset(it.x.toInt() - MARGIN + 1f, it.y.toInt() + 1f) }
    if (near.isNotEmpty()) drawPoints(near, PointMode.Points, SNOW, strokeWidth = 2f, cap = StrokeCap.Square, alpha = 0.9f)
    snow.grains.forEach { g ->
        if (g.depth == Depth.OVER) drawRect(SNOW, Offset((g.x.toInt() - MARGIN).toFloat(), g.y.toInt().toFloat()), Size(1f, 1f), alpha = (1f - g.age / (g.life * 3f)).coerceIn(0f, 0.9f))
    }
    // The fresh top of the snow on a ledge glints now and then, as the snow on the hills does.
    surface.forEachIndexed { i, at ->
        val flash = max(0f, sin(time * (0.8f + i % 5 * 0.17f) + i * 1.9f)).pow(16)
        if (flash > 0.05f) drawRect(GLINT, Offset(at.x - 0.5f, at.y - 0.5f), Size(1f, 1f), alpha = flash)
    }
}

/** The fireworks in art pixels: rockets with a bright head, sparks fading out, the glittering ones winking. */
private fun DrawScope.fireworks(f: Fireworks, time: Float) {
    f.sparks.forEachIndexed { i, s ->
        val left = 1f - s.age / s.life
        val alpha = if (s.glitter) left * (if (sin(time * 31f + i * 1.7f) > 0f) 1f else 0.15f) else left
        if (alpha > 0.03f) drawRect(Color(s.colour), Offset(s.x.toInt() - MARGIN.toFloat(), s.y.toInt().toFloat()), Size(1f, 1f), alpha.coerceAtMost(1f))
    }
    // The heart of a fresh burst: a bright core that blooms and is gone in a few frames.
    f.sparks.forEach { s ->
        if (s.age < 0.12f && !s.heavy) drawRect(Color(Fireworks.WHITE), Offset(s.x.toInt() - MARGIN.toFloat(), s.y.toInt().toFloat()), Size(1f, 1f), 0.8f)
    }
    f.rockets.forEach { r ->
        drawRect(Color(Fireworks.WHITE), Offset(r.x.toInt() - MARGIN.toFloat(), r.y.toInt().toFloat()), Size(1f, 1f))
        drawRect(Color(r.colour), Offset(r.x.toInt() - MARGIN.toFloat(), r.y.toInt() + 1f), Size(1f, 1f), 0.7f)
    }
}

/**
 * The campfire over its painted pit: a warm pool of light on the ground round it, brighter the darker it is, embers
 * glowing along the logs, flames that leap in columns, yellow-white at the heart, orange, red at the tips, a lick torn
 * off the top now and then, stepping ten times a second as pixel fire does, and the sparks it throws up.
 */
private fun campfire(f: Campfire, light: Light, time: Float, put: (Float, Float, Color, Float) -> Unit) {
    val heat = f.heat
    val x = f.x.toFloat()
    val g = f.ground.toFloat()
    val frame = (time * 10f).toInt()
    if (heat > 0.05f) {
        val dim = (1f - light.day * 0.85f) * min(1f, heat)
        val flicker = 0.85f + 0.15f * sin(time * 13f) * sin(time * 7.3f + 1f)
        // The ground round it, and the stones and logs of the pit itself, which catch it most.
        for (dx in -16..16) for (k in -2..2) {
            if (k < 0 && abs(dx) > 6) continue
            val fade = (1f - abs(dx) / 17f) * (1f - abs(k) / 3.2f)
            // Solid near the fire, dithered further out, as the windows' light falls.
            if (fade <= 0f || abs(dx) > 8 && (dx + k) % 2 != 0) continue
            put(x + dx, g + k, EMBER, (if (k < 0) 0.45f else 0.34f) * fade * dim * flicker)
        }
        for (dy in 2..(4 + heat * 6f).toInt()) for (dx in -5..5) {
            if ((dx + dy) % 2 != 0) continue
            put(x + dx, g - dy, EMBER, 0.07f * dim * flicker * (1f - abs(dx) / 6f))
        }
    }
    if (heat > 0.01f) for (dx in -2..2) {
        val glow = artHash(dx + 11, frame / 3, 43)
        put(x + dx, g - 2, if (glow > 0.5f) FIRE_EMBER else FIRE_ASH_GLOW, (0.45f + 0.55f * glow) * min(1f, heat * 2f + 0.25f))
    }
    val tall = if (heat < 0.18f) 0f else 1.5f + heat * 5.5f + f.flare * 4f
    if (tall >= 1f) for (dx in -3..3) {
        // Each column a tongue of its own height this frame, the middle ones tallest, so the outline is ragged.
        val shape = 1f - abs(dx) / 3.8f
        val h = (tall * shape * (0.35f + 0.65f * artHash(dx + 7, frame, 41))).roundToInt()
        for (k in 0 until h) {
            val share = k.toFloat() / h
            val c = when {
                share < 0.22f && abs(dx) <= 1 && h > 2 -> FIRE_CORE
                share < 0.45f -> FIRE_YELLOW
                share < 0.75f -> FIRE_ORANGE
                else -> FIRE_RED
            }
            // The upper part bends over with the wind, a pixel at a time.
            val bend = (share * share * f.lean).roundToInt()
            put(x + dx + bend, g - 2 - k, c, if (k == h - 1) 0.85f else 1f)
        }
        if (h >= 2 && artHash(dx + 3, frame, 42) > 0.72f) put(x + dx + f.lean.roundToInt(), g - 3 - h - (artHash(dx, frame, 44) * 2f).toInt(), FIRE_RED, 0.7f)
    }
    f.sparks.forEach { s ->
        val left = 1f - s.age / s.life
        put(s.x, s.y, if (left > 0.7f) FIRE_YELLOW else if (left > 0.35f) FIRE_ORANGE else FIRE_RED, left)
    }
}

/**
 * Someone out walking the path between the houses, calling in at the doors at either end: a hat, a face, a coat, legs
 * that step, and at night a lantern swinging at their side, its light round them. Knocked over, they lie in the snow a while, sit up and stand, and their hat lies
 * where it flew until they fetch it.
 */
private fun walker(w: World.Walker, light: Light, time: Float, put: (Float, Float, Color, Float) -> Unit) {
    val x = w.x
    val y = w.ground
    val stride = w.pause <= 0f && w.down <= 0f && sin(time * 8f) > 0f
    val coat = if (light.winter) COAT_WINTER else COAT_SUMMER
    val to = w.fellTo
    val bare = w.hat != null
    val body = buildList {
        when {
            // Flat on their back, head the way the blow sent them, an arm up out of the snow.
            w.down > SITTING_UP -> {
                add(Triple(-2 * to, 1, BOOT))
                add(Triple(-to, 1, coat))
                add(Triple(0, 1, coat))
                add(Triple(0, 2, coat))
                add(Triple(to, 1, FACE))
                add(Triple(2 * to, 1, HAIR))
            }
            // Sat up, legs out in front where their feet were.
            w.down > 0f -> {
                add(Triple(-2 * to, 1, BOOT))
                add(Triple(-to, 1, BOOT))
                add(Triple(0, 1, coat))
                add(Triple(0, 2, coat))
                add(Triple(-to, 2, coat))
                add(Triple(0, 3, FACE))
                add(Triple(0, 4, HAIR))
            }
            else -> {
                // Legs: together at rest and on one beat, apart on the other.
                add(Triple(0, 1, BOOT))
                if (stride) add(Triple(w.facing, 1, BOOT))
                add(Triple(0, 2, coat))
                add(Triple(0, 3, coat))
                add(Triple(-w.facing, 3, coat))
                add(Triple(0, 4, FACE))
                // Something on the head that is plainly a hat, the same either side of it: a dark pixel set off to the
                // back read as a combed fringe. A knitted cap with a bobble in winter, a straw hat with its brim the rest
                // of the year.
                when {
                    bare -> add(Triple(0, 5, HAIR))
                    light.winter -> {
                        add(Triple(0, 5, CAP))
                        add(Triple(0, 6, BOBBLE))
                    }
                    else -> {
                        add(Triple(-1, 5, STRAW))
                        add(Triple(0, 5, STRAW))
                        add(Triple(1, 5, STRAW))
                        add(Triple(0, 6, STRAW_DARK))
                    }
                }
            }
        }
    }
    // A faint dark line down the sides of the coat and boots, so the figure reads in front of a tree. None round the head,
    // where it merged with the hat into something far stranger than a hat.
    val taken = body.map { it.first to it.second }.toSet()
    val rim = HashSet<Pair<Int, Int>>()
    for ((dx, up, c) in body) if (c == BOOT || c == coat) for (ox in intArrayOf(-1, 1)) {
        val at = dx + ox to up
        if (at !in taken) rim += at
    }
    rim.forEach { (dx, up) -> put(x + dx, y - up, WALKER_LINE, 0.35f) }
    body.forEach { (dx, up, c) -> put(x + dx, y - up, c, 1f) }
    w.hat?.let { hat(it, light.winter, time, put) }
    if (light.dark) {
        // Carried at their side, or dropped in the snow beside them while they are down.
        val lx = if (w.down > 0f) x - 3 * to else x + w.facing
        val ly = if (w.down > 0f) y - 1 else y - 3 + (if (stride) 1 else 0)
        put(lx, ly, FLAME, 0.9f + 0.1f * sin(time * 11f))
        for (gx in -3..3) for (gy in -3..3) {
            val d = max(abs(gx), abs(gy))
            if (d in 1..3 && (gx + gy) % 2 == 0) put(lx + gx, ly + gy, EMBER, 0.22f / d)
        }
    }
}

/**
 * A door standing open: the room beyond it dark by day, lamp-lit at night, the lamp's light spilling over the step on to
 * the ground in front.
 */
private fun openDoor(d: Spot, dark: Boolean, put: (Float, Float, Color, Float) -> Unit) {
    for (up in 0..5) for (dx in 0..1) {
        val colour = when {
            !dark -> if (up == 0) ROOM_FLOOR else ROOM
            up >= 3 -> LAMPLIGHT_HIGH
            else -> LAMPLIGHT
        }
        put(d.x + dx.toFloat(), d.y.toFloat() - up, colour, 1f)
    }
    if (dark) for (dx in -2..3) for (k in 1..3) {
        if ((dx + k) % 2 != 0 && k > 1) continue
        put(d.x + dx.toFloat(), d.y.toFloat() + k, EMBER, 0.34f * (1f - k / 4f) * (1f - abs(dx - 0.5f) / 4f))
    }
}

/** A hat knocked off: tumbling end over end through the air, then lying in the snow the right way up. */
private fun hat(h: World.Hat, winter: Boolean, time: Float, put: (Float, Float, Color, Float) -> Unit) {
    val upright = h.lying || sin(time * 24f) > 0f
    if (winter) {
        put(h.x, h.y - 1, CAP, 1f)
        if (upright) put(h.x, h.y - 2, BOBBLE, 1f) else put(h.x + 1, h.y - 1, BOBBLE, 1f)
    } else if (upright) {
        for (dx in -1..1) put(h.x + dx, h.y - 1, STRAW, 1f)
        put(h.x, h.y - 2, STRAW_DARK, 1f)
    } else {
        for (dy in 0..2) put(h.x, h.y - 1 - dy, STRAW, 1f)
        put(h.x + 1, h.y - 2, STRAW_DARK, 1f)
    }
}

/** A snowball, two art pixels across, lit on top, with a cool line round it so it reads against the snow it is made of. */
private fun snowball(b: World.Snowball, put: (Float, Float, Color, Float) -> Unit) {
    for ((dx, dy) in BALL_LINE) put(b.x + dx, b.y + dy, LEDGE_SNOW_LINE, 0.55f)
    put(b.x - 1, b.y - 1, GLINT, 1f)
    put(b.x, b.y - 1, SNOW, 1f)
    put(b.x - 1, b.y, SNOW, 1f)
    put(b.x, b.y, LEDGE_SNOW_SETTLED, 1f)
}

/** The ring of pixels round a snowball's two by two, corners left off so it reads round. */
private val BALL_LINE = listOf(-1 to -2, 0 to -2, -1 to 1, 0 to 1, -2 to -1, -2 to 0, 1 to -1, 1 to 0)

/** How long, of the time a knocked down walker spends down, they sit up before standing. */
private const val SITTING_UP = 0.7f

private const val CLOUD_SPEED = 0.7f
private val FIRE_CORE = Color(0xFFFFF8D6)
private val FIRE_YELLOW = Color(0xFFFFD65A)
private val FIRE_ORANGE = Color(0xFFFF9434)
private val FIRE_RED = Color(0xFFD64628)
private val FIRE_EMBER = Color(0xFFFF7832)
private val FIRE_ASH_GLOW = Color(0xFF962820)
private const val SMOKE_LIFE = 6f
private val STAR = Color(0xFFFFF6E4)
private val EMBER = Color(0xFFFFB35C)
private val FLAME = Color(0xFFFFE082)
private val SMOKE = Color(0xFFA0A0B8)
private val FIREFLY = Color(0xFFFFD878)
private val SNOW = Color(0xFFECF0FF)
private val GLINT = Color(0xFFFFFFFF)
private val LEDGE_SNOW = Color(0xFFEEF2FF)
private val LEDGE_SNOW_SETTLED = Color(0xFFC8D2EC)
private val LEDGE_SNOW_LINE = Color(0xFF5A6A9A)
private val GLINT_MOON = Color(0xFFD6E2FF)
private val BIRD = Color(0xFF2A2A3A)
private val COAT_WINTER = Color(0xFFB0383A)
private val COAT_SUMMER = Color(0xFF3A5E9A)
private val FACE = Color(0xFFE8C0A0)
private val CAP = Color(0xFF2E5A8C)
private val BOBBLE = Color(0xFFF0ECE4)
private val STRAW = Color(0xFFD8B46A)
private val STRAW_DARK = Color(0xFFB08A48)
private val BOOT = Color(0xFF2A2020)
private val HAIR = Color(0xFF5A3A24)
private val ROOM = Color(0xFF241618)
private val ROOM_FLOOR = Color(0xFF3A2620)
private val LAMPLIGHT = Color(0xFFF6AA54)
private val LAMPLIGHT_HIGH = Color(0xFFFFD680)
private val WALKER_LINE = Color(0xFF14101C)

/**
 * The small world over the painted village: snow in winter, chimney smoke, fireflies on summer nights, someone walking
 * the path, birds crossing the sky, snowballs thrown at whoever walks it. Stepped by the frame clock, read where it is drawn. It keeps going across
 * repaintings of the light, which hand it the new layers through [repaint].
 */
internal class World(private var layers: VillageLayers, private var light: Light) {
    private companion object {
        /** How fast things thrown fall, in art pixels a second each second. */
        const val GRAVITY = 70f

        /** The fastest a snowball leaves the hand, in art pixels a second. */
        const val MAX_THROW = 130f

        /** The longest a step of a flying snowball may be, so it cannot pass through someone. */
        const val BALL_STEP = 1f / 120f

        /** How long someone knocked over stays down. */
        const val DOWN_SECONDS = 2.6f

        /** How much kicked up snow at once knocks someone over. */
        const val PELTED = 6f

        /**
         * A visit, in seconds: the door opens at its start, they step in at [GO_IN], it shuts at [SHUT]. Towards the end
         * it opens [REOPEN] before the end, they step out [COME_OUT] before it, and it shuts [SHUT_OUT] before it.
         */
        const val GO_IN = 0.5f
        const val SHUT = 0.9f
        const val REOPEN = 1f
        const val COME_OUT = 0.6f
        const val SHUT_OUT = 0.1f
    }

    private val random = Random(11)

    class Puff(var x: Float, var y: Float, var age: Float)
    class Fly(var x: Float, var y: Float, val home: Spot, val speed: Float, val phase: Float)
    class Bird(var x: Float, var y: Float, val speed: Float, val phase: Float)
    class Walker(var x: Float, var ground: Float, var facing: Int, var pause: Float, val path: IntRange) {
        /** Seconds left down in the snow after being knocked over, the last of them sitting up. */
        var down = 0f

        /** The way they fell: the way what hit them was going. */
        var fellTo = 1

        /** Their hat while it is off their head: flying, then lying where it came down until they pick it up. */
        var hat: Hat? = null

        /** How much kicked up snow has hit them lately, wearing off as they shake it off. */
        var pelted = 0f

        /** The door they are calling in at, for as long as the visit lasts. */
        var visiting: Spot? = null

        /** Seconds into the visit, and how long it lasts from the door opening to it shutting behind them on the way out. */
        var visit = 0f
        var stay = 0f

        /** Indoors, out of sight. */
        val inside: Boolean get() = visiting != null && visit in GO_IN..stay - COME_OUT
    }

    class Hat(var x: Float, var y: Float, var vx: Float, var vy: Float, var lying: Boolean = false)

    /** A snowball in the hand, [held], or flying, at [x], [y] of the middle layer. */
    class Snowball(var x: Float, var y: Float, var vx: Float = 0f, var vy: Float = 0f, var held: Boolean = true, var age: Float = 0f)
    class Meteor(var x: Float, var y: Float, val vx: Float, val vy: Float, var age: Float, val life: Float)

    /** A shooting star now and then on a dark night. */
    var meteor: Meteor? = null
        private set
    private var nextMeteor = 8f + random.nextFloat() * 20f

    val snow: SnowSim? = if (light.winter) {
        SnowSim(layers.width, layers.height, arrayOf(layers.farTops, layers.midTops, layers.nearTops), layers.width * layers.height / 120, layers.homes)
    } else {
        null
    }

    val smoke = ArrayList<Puff>()
    private var sinceSmoke = 0f

    var fireflies: List<Fly> = flies()
        private set

    private fun flies(): List<Fly> = if (!light.winter && light.dark) {
        List(26) {
            val x = random.nextInt(layers.width)
            val home = Spot(x, layers.nearTops[x] - random.nextInt(4, 26))
            Fly(home.x.toFloat(), home.y.toFloat(), home, 2f + random.nextFloat() * 3f, random.nextFloat() * 6.28f)
        }
    } else {
        emptyList()
    }

    /** A flock now and then, by day. */
    val birds = ArrayList<Bird>()
    private var nextFlock = 6f + random.nextFloat() * 10f
    private var nextGust = 2f + random.nextFloat() * 3f

    /** The door standing open as the walker goes in or comes out, if one is. */
    val openDoor: Spot?
        get() = walker?.let { w ->
            w.visiting?.takeIf { w.visit < SHUT || w.visit in w.stay - REOPEN..w.stay - SHUT_OUT }
        }

    /** Snowballs in the hand or in the air. */
    val snowballs = ArrayList<Snowball>()

    /** A snowball made in the hand at [at], in the middle layer's art pixels, if there is snow to make it of. */
    fun scoop(at: Offset): Snowball? {
        if (snow == null) return null
        return Snowball(at.x, at.y).also { snowballs += it }
    }

    /** Lets [ball] go at [vx], [vy] art pixels a second, no faster than a throw can be: thrown, or at no speed dropped. */
    fun throwBall(ball: Snowball, vx: Float, vy: Float) {
        val speed = hypot(vx, vy)
        val k = if (speed > MAX_THROW) MAX_THROW / speed else 1f
        ball.vx = vx * k
        ball.vy = vy * k
        ball.held = false
        if (speed * k > 25f) snow?.heard?.add(SnowSim.Heard(SnowSim.Kind.Thrown, ball.x, speed * k / MAX_THROW))
    }

    /** The campfire, where there was room for its pit. */
    val fire: Campfire? = layers.campfire?.let { Campfire(it.x, it.y, light) }

    /**
     * Whoever walks the longest path, if the village has one. Where the campfire stands on it, they walk the longer half
     * to the fire and back rather than through it.
     */
    val walker: Walker? = layers.paths.maxByOrNull { it.last - it.first }?.let { whole ->
        val pit = fire?.x
        val path = if (pit == null || pit !in whole) whole else if (pit - whole.first > whole.last - pit) whole.first..pit - 5 else pit + 5..whole.last
        val x = (path.first + path.last) / 2
        Walker(x.toFloat(), layers.midTops[x].toFloat(), 1, 0f, path)
    }

    private var time = 0f

    fun repaint(layers: VillageLayers, light: Light) {
        if (this.layers === layers) return
        val nightFell = light.dark != this.light.dark
        this.layers = layers
        this.light = light
        if (nightFell) fireflies = flies()
    }

    /** The New Year's fireworks, made when the first rocket goes up. */
    var fireworks: Fireworks? = null
        private set

    fun step(dt: Float, pointer: SnowSim.Pointer?, now: LocalDateTime) {
        time += dt
        val lively = Fireworks.intensity(now)
        if (lively > 0f && fireworks == null) fireworks = Fireworks(layers.width, layers.midTops)
        fireworks?.let { f ->
            f.step(dt, lively)
            if (lively == 0f && f.rockets.isEmpty() && f.sparks.isEmpty()) fireworks = null
        }
        snow?.let { sim ->
            sim.advance(dt, pointer)
            walker?.let { pelt(it, sim, dt) }
            nextGust -= dt
            if (nextGust <= 0f && layers.ridges.isNotEmpty()) {
                // The stronger the wind, the sooner the next gust takes snow off a crest.
                nextGust = (4f - sim.wind * 0.3f).coerceAtLeast(0.8f) + random.nextFloat() * 2.5f
                sim.gust(layers.ridges[random.nextInt(layers.ridges.size)])
            }
        }
        val wind = snow?.wind ?: (1.5f + sin(time * 0.13f) * 1.5f)
        fire?.let { f ->
            f.step(dt, light, wind, pointer, smoke)
            snow?.warm(f.x - 5..f.x + 5, f.heat)
        }
        if (light.winter || light.dark) {
            sinceSmoke += dt
            if (sinceSmoke > 0.7f) {
                sinceSmoke = 0f
                layers.chimneys.forEach { c -> smoke += Puff(c.x.toFloat(), c.y.toFloat(), 0f) }
            }
        }
        smoke.forEach { p -> p.age += dt; p.y -= 2.4f * dt; p.x += (0.8f + wind * 0.25f) * dt }
        smoke.removeAll { it.age > SMOKE_LIFE }
        fireflies.forEach { fly ->
            fly.x += (random.nextFloat() - 0.5f) * 6f * dt + (fly.home.x - fly.x) * 0.2f * dt
            fly.y += (random.nextFloat() - 0.5f) * 6f * dt + (fly.home.y - fly.y) * 0.2f * dt
        }
        stepBirds(dt)
        walker?.let { stepWalker(it, dt) }
        snow?.let { stepSnowballs(it, dt) }
        stepMeteor(dt)
    }

    /** Flies each snowball let go, in small steps so a fast one cannot pass through someone, until it bursts or is gone. */
    private fun stepSnowballs(snow: SnowSim, dt: Float) {
        if (snowballs.isEmpty()) return
        val steps = ceil(dt / BALL_STEP).toInt().coerceAtLeast(1)
        val h = dt / steps
        snowballs.removeAll { b ->
            if (b.held) return@removeAll false
            b.age += dt
            repeat(steps) {
                val before = b.y
                b.vy += GRAVITY * h
                b.x += b.vx * h
                b.y += b.vy * h
                val w = walker
                if (w != null && w.down <= 0f && !w.inside && abs(b.x - w.x) <= 1.5f && b.y in w.ground - 7f..w.ground) {
                    knock(w, if (b.vx > 0f) 1 else if (b.vx < 0f) -1 else -w.facing, snow)
                    burst(snow, Depth.MID, b.x, b.y, b.vx, 8)
                    return@removeAll true
                }
                val column = b.x.toInt()
                if (column in 0 until layers.width && b.vy > 0f) {
                    // On the middle ground where it comes down onto it from above. Let go lower, in front of it, it falls
                    // on to the near ground instead.
                    val mid = snow.surface(Depth.MID, column)
                    val depth = when {
                        before < mid && b.y >= mid -> Depth.MID
                        b.y >= snow.surface(Depth.NEAR, column) -> Depth.NEAR
                        else -> -1
                    }
                    if (depth >= 0) {
                        val top = snow.surface(depth, column)
                        burst(snow, depth, b.x, top, b.vx, 10)
                        for (dx in -1..1) snow.land(depth, column + dx, if (dx == 0) 0.6f else 0.3f)
                        snow.heard += SnowSim.Heard(SnowSim.Kind.Splat, b.x, 1f)
                        return@removeAll true
                    }
                }
            }
            b.age > 8f || b.x < -10f || b.x > layers.width + 10f || b.y > layers.height + 4f
        }
    }

    /** Snow bursting into grains at [x], [y] of [depth], a little of the speed of what burst carried on. */
    private fun burst(snow: SnowSim, depth: Int, x: Float, y: Float, vx: Float, count: Int) {
        repeat(count) {
            snow.grains += SnowSim.Grain(
                x + random.nextFloat() * 2f - 1f, y - random.nextFloat(),
                vx * 0.15f + (random.nextFloat() - 0.5f) * 14f, -4f - random.nextFloat() * 8f,
                0f, 0.6f + random.nextFloat() * 0.6f, depth,
            )
        }
    }

    /** Snow kicked up by the pointer hits whoever is in its way, and enough of it at once knocks them over. */
    private fun pelt(w: Walker, snow: SnowSim, dt: Float) {
        w.pelted = (w.pelted - dt * 3f).coerceAtLeast(0f)
        if (w.down > 0f || w.inside) return
        for (g in snow.grains) {
            if (!g.kicked || g.depth != Depth.MID || g.age >= g.life || abs(g.vx) < 6f) continue
            if (abs(g.x - w.x) > 1.5f || g.y !in w.ground - 7f..w.ground) continue
            g.age = g.life
            w.pelted += 1f
            if (w.pelted >= PELTED) {
                knock(w, if (g.vx > 0f) 1 else -1, snow)
                return
            }
        }
    }

    /** Knocks [w] over towards [to], their hat flying off the same way. */
    private fun knock(w: Walker, to: Int, snow: SnowSim) {
        w.down = DOWN_SECONDS
        w.fellTo = to
        w.pause = 0f
        w.visiting = null
        w.pelted = 0f
        if (w.hat == null) w.hat = Hat(w.x, w.ground - 5f, to * (7f + random.nextFloat() * 6f), -16f - random.nextFloat() * 6f)
        snow.heard += SnowSim.Heard(SnowSim.Kind.Knocked, w.x, 1f)
    }

    private fun stepMeteor(dt: Float) {
        meteor?.let { m ->
            m.age += dt
            m.x += m.vx * dt
            m.y += m.vy * dt
            if (m.age >= m.life) meteor = null
        }
        if (light.night < 0.4f) return
        nextMeteor -= dt
        if (nextMeteor > 0f || meteor != null) return
        nextMeteor = 15f + random.nextFloat() * 25f
        // Across the top of the sky, slanting down, gone in under a second.
        val right = random.nextBoolean()
        meteor = Meteor(
            random.nextFloat() * layers.width, layers.height * (0.05f + random.nextFloat() * 0.25f),
            (if (right) 1f else -1f) * (70f + random.nextFloat() * 40f), 25f + random.nextFloat() * 20f,
            0f, 0.6f + random.nextFloat() * 0.4f,
        )
    }

    private fun stepBirds(dt: Float) {
        val daylight = !light.dark || (light.glow > 0.3f && !light.moon)
        nextFlock -= dt
        if (nextFlock <= 0f && daylight && birds.isEmpty()) {
            nextFlock = (if (light.winter) 40f else 18f) + random.nextFloat() * 30f
            val count = if (light.winter) 2 + random.nextInt(2) else 3 + random.nextInt(4)
            val y = layers.height * (0.16f + random.nextFloat() * 0.25f)
            val speed = 9f + random.nextFloat() * 5f
            // A loose V: the leader in front, the rest trailing behind it to either side.
            repeat(count) { i ->
                val rank = (i + 1) / 2
                val side = if (i % 2 == 0) 1 else -1
                birds += Bird(-4f - rank * 5f - random.nextFloat() * 2f, y + rank * 2f * side, speed, random.nextFloat() * 6.28f)
            }
        }
        birds.forEach { b -> b.x += b.speed * dt; b.y += sin(time * 0.8f + b.phase) * 0.6f * dt }
        birds.removeAll { it.x > layers.width + 6 }
    }

    private fun stepWalker(w: Walker, dt: Float) {
        val column = w.x.toInt().coerceIn(0, layers.width - 1)
        // They walk on top of the snow and press it down where they step.
        w.ground = snow?.surface(Depth.MID, column) ?: layers.midTops[column].toFloat()
        val hat = w.hat
        if (hat != null && !hat.lying) {
            hat.vy += GRAVITY * dt
            hat.x = (hat.x + hat.vx * dt).coerceIn(w.path.first.toFloat(), w.path.last.toFloat())
            hat.y += hat.vy * dt
            val under = hat.x.toInt().coerceIn(0, layers.width - 1)
            val ground = snow?.surface(Depth.MID, under) ?: layers.midTops[under].toFloat()
            if (hat.vy > 0f && hat.y >= ground) {
                hat.y = ground
                hat.lying = true
            }
        }
        if (w.down > 0f) {
            w.down -= dt
            return
        }
        if (w.visiting != null) {
            w.visit += dt
            if (w.visit >= w.stay) w.visiting = null
            return
        }
        if (w.pause > 0f) {
            w.pause -= dt
            return
        }
        if (hat != null) {
            // Up again, they go and pick their hat out of the snow before they walk on.
            if (!hat.lying) return
            val dx = hat.x - w.x
            if (abs(dx) < 0.6f) {
                w.hat = null
                w.pause = 0.8f
                return
            }
            w.facing = if (dx > 0f) 1 else -1
            w.x += w.facing * 2.2f * dt
            snow?.tread(Depth.MID, column, 0.4f)
            return
        }
        w.x += w.facing * 2.2f * dt
        snow?.tread(Depth.MID, column, 0.4f)
        if (w.x <= w.path.first || w.x >= w.path.last) {
            w.x = w.x.coerceIn(w.path.first.toFloat(), w.path.last.toFloat())
            w.facing = -w.facing
            // At a door they go in and stay a while, longer after dark, then come out and set off back. At a burning fire
            // on a dark night they stand and warm themselves a good while. Anywhere else they stop a moment.
            val warming = fire != null && light.dark && fire.heat > 0.5f && abs(w.x - fire.x) < 7f
            val door = layers.doors.firstOrNull { abs(it.x + 0.5f - w.x) <= 1.5f }
            if (door != null && !warming) {
                w.visiting = door
                w.visit = 0f
                w.stay = if (light.dark) 14f + random.nextFloat() * 26f else 6f + random.nextFloat() * 14f
            } else {
                w.pause = if (warming) 6f + random.nextFloat() * 10f else 2f + random.nextFloat() * 5f
            }
        } else if (random.nextFloat() < dt * 0.04f) {
            w.pause = 1f + random.nextFloat() * 2f
        }
    }
}

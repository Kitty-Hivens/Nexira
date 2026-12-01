package hivens.village

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import hivens.background.api.BackgroundFrame
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.LocalDateTime
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random
import kotlin.time.Duration.Companion.seconds

/** How many art pixels tall the scene is drawn, whatever the window: a taller window gets bigger art pixels. */
private const val ART_HEIGHT = 228

/**
 * The village drawn live behind a window: the painted layers for the light of the moment, painted again off the
 * drawing thread as the sun or the moon moves, and over them what moves every frame. Holds still while [frame] asks it
 * to, drawing one frame.
 */
@Composable
internal fun VillageScene(frame: BackgroundFrame, modifier: Modifier, clock: () -> LocalDateTime = LocalDateTime::now) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        val widthPx = constraints.maxWidth
        val heightPx = constraints.maxHeight
        if (widthPx <= 0 || heightPx <= 0) return@BoxWithConstraints
        val scale = max(2, (heightPx / ART_HEIGHT.toFloat()).roundToInt())
        val artWidth = ceil(widthPx / scale.toFloat()).toInt()
        val artHeight = ceil(heightPx / scale.toFloat()).toInt()

        var light by remember { mutableStateOf(Light.at(clock())) }
        LaunchedEffect(frame.still) {
            if (frame.still) return@LaunchedEffect
            while (true) {
                delay(30.seconds)
                light = Light.at(clock())
            }
        }
        // Painted again only when the light moved by something an art pixel can show.
        val key = PaintKey(artWidth, artHeight, (light.bodyX * artWidth).roundToInt(), (light.bodyY * artHeight).roundToInt(),
            (light.phase * 40).roundToInt(), light.moon, light.winter, (light.moonPhase * 16).toInt())
        val painted by produceState<Painted?>(null, key) {
            value = withContext(Dispatchers.Default) { Painted(VillageArt(artWidth, artHeight, light).paint()) }
        }
        val scene = painted ?: return@BoxWithConstraints
        val motion = remember(scene) { Motion(scene.layers, light) }
        var time by remember { mutableFloatStateOf(0f) }
        LaunchedEffect(scene, frame.still) {
            if (frame.still) return@LaunchedEffect
            var last = -1L
            while (true) {
                withFrameNanos { now ->
                    if (last >= 0) {
                        val dt = ((now - last) / 1e9f).coerceAtMost(0.1f)
                        motion.step(dt)
                        time += dt
                    }
                    last = now
                }
            }
        }
        Canvas(Modifier.fillMaxSize()) { draw(scene, motion, time, scale) }
    }
}

/** What the scene is painted again for. */
private data class PaintKey(val width: Int, val height: Int, val x: Int, val y: Int, val phase: Int, val moon: Boolean, val winter: Boolean, val moonPhase: Int)

/** The painted layers as images, made once per painting. */
private class Painted(val layers: VillageLayers) {
    val sky: ImageBitmap = imageOf(layers.sky, layers.width, layers.height)
    val aurora: ImageBitmap? = layers.aurora?.let { imageOf(it, layers.width, layers.height) }
    val clouds: ImageBitmap = imageOf(layers.clouds, layers.width, layers.height)
    val ground: ImageBitmap = imageOf(layers.ground, layers.width, layers.height)
}

private fun DrawScope.draw(scene: Painted, motion: Motion, time: Float, scale: Int) {
    val layers = scene.layers
    val full = IntSize(layers.width * scale, layers.height * scale)
    fun image(image: ImageBitmap, x: Int = 0, alpha: Float = 1f) =
        drawImage(image, dstOffset = IntOffset(x, 0), dstSize = full, alpha = alpha, filterQuality = FilterQuality.None)
    fun pixel(x: Float, y: Float, colour: Color, alpha: Float = 1f, size: Int = 1) =
        drawRect(colour, Offset(x.toInt() * scale.toFloat(), y.toInt() * scale.toFloat()), Size((scale * size).toFloat(), (scale * size).toFloat()), alpha.coerceIn(0f, 1f))

    image(scene.sky)
    layers.stars.forEachIndexed { i, star ->
        val twinkle = 0.5f + 0.5f * sin(time * (1.3f + i % 5 * 0.4f) + i)
        pixel(star.x.toFloat(), star.y.toFloat(), STAR, twinkle * 0.8f)
    }
    scene.aurora?.let { image(it, alpha = 0.72f + 0.28f * sin(time * 0.45f)) }
    // The clouds drift left to right and come round again.
    val drift = (time * CLOUD_SPEED) % layers.width
    image(scene.clouds, x = (drift * scale).toInt())
    image(scene.clouds, x = ((drift - layers.width) * scale).toInt())
    image(scene.ground)
    layers.windows.forEachIndexed { i, w ->
        val flicker = 0.10f * (0.5f + 0.5f * sin(time * 2.1f + i * 1.7f)) * (0.5f + 0.5f * sin(time * 0.7f + i))
        for (gx in 0..2) for (gy in 0..2) if (gx != 1 && gy != 1) pixel((w.x + gx).toFloat(), (w.y + gy).toFloat(), EMBER, flicker)
    }
    layers.torches.forEachIndexed { i, t -> pixel(t.x.toFloat(), (t.y - 1).toFloat(), FLAME, 0.4f + 0.6f * (0.5f + 0.5f * sin(time * 9f + i * 2f))) }
    motion.smoke.forEach { puff -> pixel(puff.x, puff.y, SMOKE, (1f - puff.age / SMOKE_LIFE) * 0.55f) }
    motion.fireflies.forEach { fly -> pixel(fly.x, fly.y, FIREFLY, 0.25f + 0.75f * (0.5f + 0.5f * sin(time * fly.speed + fly.phase))) }
    motion.flakes.forEach { flake -> pixel(flake.x, flake.y, SNOW, 0.45f + flake.depth * 0.5f, if (flake.depth > 0.92f) 2 else 1) }
}

private const val CLOUD_SPEED = 0.7f
private const val SMOKE_LIFE = 6f
private val STAR = Color(0xFFFFF6E4)
private val EMBER = Color(0xFFFFB35C)
private val FLAME = Color(0xFFFFE082)
private val SMOKE = Color(0xFFA0A0B8)
private val FIREFLY = Color(0xFFFFD878)
private val SNOW = Color(0xFFECF0FF)

/** What moves over the painted village: snow, chimney smoke, fireflies. Stepped by the frame clock, read where it is drawn. */
private class Motion(private val layers: VillageLayers, light: Light) {
    private val random = Random(11)

    class Flake(var x: Float, var y: Float, val depth: Float, val sway: Float)
    class Puff(var x: Float, var y: Float, var age: Float)
    class Fly(var x: Float, var y: Float, val home: Spot, val speed: Float, val phase: Float)

    val flakes: List<Flake> = if (light.winter) {
        List(layers.width * layers.height / 140) {
            Flake(random.nextFloat() * layers.width, random.nextFloat() * layers.height, random.nextFloat(), random.nextFloat() * 6.28f)
        }
    } else {
        emptyList()
    }

    val smoke = ArrayList<Puff>()
    private val smoking = light.winter || light.dark
    private var sinceSmoke = 0f

    val fireflies: List<Fly> = if (!light.winter && light.dark) {
        List(26) {
            val x = random.nextInt(layers.width)
            val home = Spot(x, layers.nearTops[x] - random.nextInt(4, 26))
            Fly(home.x.toFloat(), home.y.toFloat(), home, 2f + random.nextFloat() * 3f, random.nextFloat() * 6.28f)
        }
    } else {
        emptyList()
    }

    private var time = 0f

    fun step(dt: Float) {
        time += dt
        val wind = 1.5f + sin(time * 0.13f) * 1.5f
        flakes.forEach { f ->
            f.y += (4f + f.depth * 12f) * dt
            f.x += (wind * (0.4f + f.depth) + sin(time * 1.3f + f.sway) * 1.2f) * dt
            if (f.y >= layers.height) { f.y -= layers.height; f.x = random.nextFloat() * layers.width }
            if (f.x >= layers.width) f.x -= layers.width
            if (f.x < 0) f.x += layers.width
        }
        if (smoking) {
            sinceSmoke += dt
            if (sinceSmoke > 0.7f) {
                sinceSmoke = 0f
                layers.chimneys.forEach { c -> smoke += Puff(c.x.toFloat(), c.y.toFloat(), 0f) }
            }
            smoke.forEach { p -> p.age += dt; p.y -= 2.4f * dt; p.x += (0.8f + wind * 0.3f) * dt }
            smoke.removeAll { it.age > SMOKE_LIFE }
        }
        fireflies.forEach { fly ->
            fly.x += (random.nextFloat() - 0.5f) * 6f * dt + (fly.home.x - fly.x) * 0.2f * dt
            fly.y += (random.nextFloat() - 0.5f) * 6f * dt + (fly.home.y - fly.y) * 0.2f * dt
        }
    }
}

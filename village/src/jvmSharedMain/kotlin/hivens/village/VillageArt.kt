package hivens.village

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** A point of the art, in art pixels. */
internal data class Spot(val x: Int, val y: Int)

/**
 * The village painted once for a [Light], in layers of [width] by [height] art pixels, ARGB and not premultiplied: the
 * sky with its stars and its sun or moon, the aurora apart so it can shimmer, the clouds apart so they can drift, and
 * the ground, transparent above the hills. What moves is drawn over these by the scene from the spots kept here: the
 * chimneys, the lit windows, the torches and the tops of the ground.
 */
internal class VillageLayers(
    val width: Int,
    val height: Int,
    val sky: IntArray,
    val aurora: IntArray?,
    val clouds: IntArray,
    val ground: IntArray,
    val chimneys: List<Spot>,
    val windows: List<Spot>,
    val torches: List<Spot>,
    val stars: List<Spot>,
    val nearTops: IntArray,
)

/** Paints [VillageLayers]. Deterministic for a [seed]: the same light gives the same village. */
internal class VillageArt(private val width: Int, private val height: Int, private val light: Light, private val seed: Int = 7) {

    private val random = Random(seed)
    private val winter = light.winter
    private val bodyX = (width * light.bodyX).roundToInt()
    private val bodyY = (height * light.bodyY).roundToInt()
    private val horizon = (height * Light.HORIZON).roundToInt()

    private val chimneys = ArrayList<Spot>()
    private val windows = ArrayList<Spot>()
    private val torches = ArrayList<Spot>()
    private val twinkling = ArrayList<Spot>()

    fun paint(): VillageLayers {
        val sky = IntArray(width * height)
        on(sky) { sky(); stars(); body() }
        val aurora = if (winter && light.night > 0.15f) IntArray(width * height).also { on(it) { aurora() } } else null
        val clouds = IntArray(width * height)
        on(clouds) { clouds() }
        val ground = IntArray(width * height)
        val near = hills(base = height - 22, amplitude = 8f, step = 2, seed = 29)
        on(ground) {
            val far = hills(base = horizon - 4, amplitude = 14f, step = 2, seed = 3)
            layer(far) { x, y, top -> haze(x, y, top) }
            mist(horizon - 10, horizon + 12)
            val mid = hills(base = horizon + 22, amplitude = 18f, step = 3, seed = 11)
            layer(mid) { x, y, top -> middle(x, y, top) }
            if (winter) spruces(mid) else oaks(mid)
            houses(mid)
            mist(horizon + 30, horizon + 46, strength = 0.30f)
            layer(near) { x, y, top -> foreground(x, y, top) }
            torches(near)
        }
        return VillageLayers(width, height, sky, aurora, clouds, ground, chimneys, windows, torches, twinkling, near)
    }

    // ── Drawing on one layer ──────────────────────────────────────────────────

    private var px = IntArray(0)

    private inline fun on(target: IntArray, paint: () -> Unit) {
        px = target
        paint()
    }

    private fun rgb(r: Int, g: Int, b: Int, a: Int = 255) =
        (a.coerceIn(0, 255) shl 24) or (r.coerceIn(0, 255) shl 16) or (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)

    private fun a(c: Int) = (c ushr 24) and 0xFF
    private fun r(c: Int) = (c shr 16) and 0xFF
    private fun g(c: Int) = (c shr 8) and 0xFF
    private fun b(c: Int) = c and 0xFF

    private fun mix(x: Int, y: Int, t: Float): Int {
        val k = t.coerceIn(0f, 1f)
        fun ch(p: Int, q: Int) = (p + (q - p) * k).roundToInt()
        return rgb(ch(r(x), r(y)), ch(g(x), g(y)), ch(b(x), b(y)), ch(a(x), a(y)))
    }

    /** One colour for the day, the dusk and the night, mixed by the light. */
    private fun tone(dusk: Int, day: Int, night: Int): Int =
        if (light.phase >= 0f) mix(dusk, day, light.day) else mix(dusk, night, light.night)

    private fun set(x: Int, y: Int, c: Int) {
        if (x in 0 until width && y in 0 until height) px[y * width + x] = c
    }

    private fun get(x: Int, y: Int): Int = px[y.coerceIn(0, height - 1) * width + x.coerceIn(0, width - 1)]

    /** [c] over what is there at [alpha], keeping a transparent pixel transparent where nothing was painted yet. */
    private fun blend(x: Int, y: Int, c: Int, alpha: Float) {
        if (x !in 0 until width || y !in 0 until height) return
        val under = get(x, y)
        if (a(under) == 0) set(x, y, (c and 0xFFFFFF) or ((alpha.coerceIn(0f, 1f) * 255).roundToInt() shl 24))
        else set(x, y, mix(under, c or (0xFF shl 24), alpha))
    }

    private fun bayer(x: Int, y: Int): Float = BAYER[(y and 3) * 4 + (x and 3)] / 16f

    private fun posterise(c: Int, x: Int, y: Int, step: Int): Int {
        val d = bayer(x, y) - 0.5f
        fun q(v: Int) = (((v + d * step) / step).roundToInt() * step).coerceIn(0, 255)
        return rgb(q(r(c)), q(g(c)), q(b(c)), a(c))
    }

    /** How near [x], [y] is to the sun or the moon, 1 on it and falling away over [reach]. */
    private fun near(x: Int, y: Int, reach: Float): Float {
        val dx = (x - bodyX) / reach
        val dy = (y - bodyY) / (reach * 0.6f)
        return exp(-(dx * dx + dy * dy))
    }

    /** The light the sun or the moon throws on what faces it. */
    private val rim: Int get() = if (light.moon) rgb(150, 164, 214) else tone(rgb(214, 112, 84), rgb(252, 236, 190), rgb(214, 112, 84))

    // ── Sky ───────────────────────────────────────────────────────────────────

    private fun sky() {
        val dusk = if (winter) WINTER_DUSK else DUSK
        val stops = IntArray(dusk.size) { tone(dusk[it], DAY[it], NIGHT[it]) }
        val warm = if (light.moon) rgb(120, 140, 200) else if (winter) rgb(236, 150, 136) else rgb(236, 124, 78)
        val core = if (light.moon) rgb(200, 212, 245) else if (winter) rgb(255, 214, 176) else rgb(255, 196, 120)
        for (y in 0 until height) for (x in 0 until width) {
            val t = (y.toFloat() / horizon).coerceIn(0f, 1f)
            val pos = t * t * (stops.size - 1)
            val i = min(pos.toInt(), stops.size - 2)
            var c = mix(stops[i], stops[i + 1], pos - i)
            c = mix(c, warm, near(x, y, width * 0.28f) * 0.85f * light.glow)
            c = mix(c, core, near(x, y, width * 0.08f) * 0.7f * max(light.glow, 0.35f))
            set(x, y, posterise(c, x, y, 8))
        }
    }

    private fun stars() {
        val shown = (light.night * 1.4f + 0.25f - light.day * 2f).coerceIn(0f, 1f)
        if (shown <= 0f) return
        repeat(width * height / 260) {
            val x = random.nextInt(width)
            val y = random.nextInt((horizon * 0.62f).toInt())
            val fade = (1f - y / (horizon * 0.62f)) * shown
            if (near(x, y, width * 0.3f) > 0.25f) return@repeat
            val bright = random.nextFloat()
            val c = if (bright > 0.85f) rgb(255, 246, 228) else rgb(196, 190, 230)
            blend(x, y, c, (0.2f + bright * 0.6f) * fade)
            if (bright > 0.96f) {
                blend(x - 1, y, c, 0.35f * fade); blend(x + 1, y, c, 0.35f * fade)
                blend(x, y - 1, c, 0.35f * fade); blend(x, y + 1, c, 0.35f * fade)
            }
            if (bright > 0.9f) twinkling += Spot(x, y)
        }
    }

    /** The sun or the moon: a square, as Minecraft draws them, with a halo stepping out in dithered rings. */
    private fun body() {
        val half = if (light.moon) 6 else 8
        val haloColour = if (light.moon) rgb(170, 186, 240) else rgb(255, 178, 104)
        for (d in 40 downTo half + 1) {
            val alpha = (if (light.moon) 0.35f else 0.55f) * exp(-(d - half) / 9f)
            for (y in bodyY - d..bodyY + d) for (x in bodyX - d..bodyX + d) {
                if (max(abs(x - bodyX), abs(y - bodyY)) != d) continue
                if (bayer(x, y) < alpha * 1.6f) blend(x, y, haloColour, alpha)
            }
        }
        if (light.moon) moon(half) else {
            val core = tone(rgb(255, 241, 200), rgb(255, 252, 238), rgb(255, 241, 200))
            for (y in bodyY - half..bodyY + half) for (x in bodyX - half..bodyX + half) {
                val edge = max(abs(x - bodyX), abs(y - bodyY)) == half
                set(x, y, if (edge) rgb(255, 214, 140) else core)
            }
            for (y in bodyY - half + 2..bodyY - half + 4) for (x in bodyX - half + 2..bodyX - half + 5) set(x, y, rgb(255, 252, 236))
        }
    }

    /** A square moon lit by its phase: waxing from the right, waning from the left, a few craters on it. */
    private fun moon(half: Int) {
        val size = half * 2 + 1
        val f = light.moonPhase
        val lit = (if (f <= 0.5f) f * 2f else (1f - f) * 2f)
        val litColumns = (size * lit).roundToInt()
        for (y in 0 until size) for (x in 0 until size) {
            val fromRight = f <= 0.5f
            val shown = if (fromRight) x >= size - litColumns else x < litColumns
            val c = if (shown) rgb(226, 230, 244) else rgb(44, 48, 78)
            set(bodyX - half + x, bodyY - half + y, c)
        }
        listOf(3 to 4, 8 to 9, 5 to 10, 10 to 3).forEach { (cx, cy) ->
            if (cx < size && cy < size) {
                val c = get(bodyX - half + cx, bodyY - half + cy)
                set(bodyX - half + cx, bodyY - half + cy, mix(c, rgb(150, 156, 190), 0.6f))
            }
        }
    }

    /** Curtains of light high in the night sky, a green hem fading upwards through teal into violet, in fine rays. */
    private fun aurora() {
        val rays = Random(seed * 31)
        val streak = FloatArray(width) { 0.55f + 0.45f * rays.nextFloat() }
        for (x in 1 until width) streak[x] = streak[x] * 0.5f + streak[x - 1] * 0.5f
        val strength = light.night.coerceIn(0f, 1f)
        for (x in 0 until width) {
            val hem = height * 0.30f + sin(x / 31f) * 9f + sin(x / 83f + 2f) * 14f + sin(x / 11f) * 2f
            val length = 26f + sin(x / 47f + 1f) * 10f
            val fold = 0.55f + 0.45f * sin(x / 19f + sin(x / 53f) * 2f)
            for (y in (hem - length).toInt().coerceAtLeast(0)..hem.toInt() + 2) {
                val up = ((hem - y) / length).coerceIn(0f, 1f)
                val alpha = (if (y > hem) 0.5f * (1f - (y - hem) / 3f) else (1f - up) * (1f - up) * 0.75f + 0.08f) * streak[x] * fold * strength
                val c = when {
                    up < 0.12f -> rgb(150, 255, 200)
                    up < 0.5f -> mix(rgb(80, 220, 160), rgb(60, 170, 170), (up - 0.12f) / 0.38f)
                    else -> mix(rgb(60, 170, 170), rgb(120, 90, 200), (up - 0.5f) / 0.5f)
                }
                if (bayer(x, y) < alpha * 1.5f) blend(x, y, c, alpha)
            }
        }
    }

    /** Puffy clouds in bands, lit on top from the side of the sun or the moon and shaded beneath. */
    private fun clouds() {
        val bands = listOf(horizon * 0.26f to 0.8f, horizon * 0.46f to 0.9f, horizon * 0.66f to 0.75f)
        bands.forEachIndexed { band, (cy, density) ->
            var x = random.nextInt(-40, 0)
            while (x < width) {
                val length = random.nextInt(22, 70)
                val y0 = (cy + random.nextInt(-6, 7)).toInt()
                if (random.nextFloat() < density) cloud(x, y0, length, band)
                x += length + random.nextInt(14, 52)
            }
        }
    }

    /**
     * One cumulus: a row of overlapping puffs of different sizes over a flattened base, [length] art pixels wide with
     * its base on [base]. Lit from above towards the light, a mid tone through the body, shade along the base, and edges
     * dithered so it reads soft.
     */
    private fun cloud(x0: Int, base: Int, length: Int, band: Int) {
        class Puff(val x: Float, val y: Float, val r: Float)
        val puffs = ArrayList<Puff>()
        var x = x0 + 3f
        while (x < x0 + length - 3) {
            val middle = 1f - abs((x - x0) / length - 0.5f) * 2f
            val r = 3f + random.nextFloat() * 3f + middle * 6f
            puffs += Puff(x, base - r * 0.55f, r)
            x += r * (0.7f + random.nextFloat() * 0.5f)
        }
        if (puffs.isEmpty()) return
        val left = (puffs.minOf { it.x - it.r }).toInt() - 1
        val right = (puffs.maxOf { it.x + it.r }).toInt() + 1
        val top = (puffs.minOf { it.y - it.r }).toInt() - 1
        val bottom = base + 2
        val highlight = if (light.moon) rgb(150, 162, 206) else tone(if (winter) rgb(250, 206, 196) else rgb(255, 190, 150), rgb(252, 253, 255), rgb(150, 162, 206))
        val body = tone(if (winter) rgb(120, 104, 150) else rgb(132, 84, 118), rgb(226, 232, 242), rgb(52, 56, 90))
        val shade = tone(if (winter) rgb(66, 64, 112) else rgb(72, 44, 90), rgb(176, 188, 210), rgb(28, 30, 56))
        val towardsLight = if (x0 + length / 2 < bodyX) 1f else -1f
        for (y in top..bottom) for (xx in left..right) {
            // How far inside the cloud this pixel is: the deepest it sits in any puff, cut flat along the base.
            var depth = Float.NEGATIVE_INFINITY
            var lift = 0f
            for (p in puffs) {
                val dx = xx - p.x
                val dy = y - p.y
                val d = p.r - sqrt(dx * dx + dy * dy)
                if (d > depth) {
                    depth = d
                    lift = (-dy + dx * towardsLight * 0.6f) / p.r
                }
            }
            depth = min(depth, (base - y).toFloat() + 1f)
            if (depth < 0f) continue
            // The rim is dithered rather than cut, which gives the cloud its fluff.
            if (depth < 1f && bayer(xx, y) > depth) continue
            val heightShare = ((base - y).toFloat() / (base - top).coerceAtLeast(1)).coerceIn(0f, 1f)
            var c = mix(shade, body, (heightShare * 1.6f).coerceIn(0f, 1f))
            if (lift > 0.35f) c = mix(c, highlight, ((lift - 0.35f) * 1.8f).coerceIn(0f, 1f) * (0.55f + light.glow * 0.45f))
            val warmBelow = near(xx, bodyY, width * 0.32f) * light.glow
            if (base - y < 2) c = mix(c, highlight, warmBelow * 0.7f)
            c = mix(c, shade, band * 0.06f)
            set(xx, y, posterise(c, xx, y, 10))
        }
    }

    // ── Ground ────────────────────────────────────────────────────────────────

    private fun hills(base: Int, amplitude: Float, step: Int, seed: Int): IntArray {
        val r = Random(seed)
        val tops = IntArray(width)
        var walk = 0
        var x = 0
        while (x < width) {
            walk = (walk + r.nextInt(-1, 2)).coerceIn(-3, 3)
            val wave = sin(x / width.toFloat() * 7f + seed) * amplitude + sin(x / width.toFloat() * 19f + seed * 2) * amplitude * 0.3f
            val top = ((base - wave - walk * step) / step).roundToInt() * step
            val run = step * r.nextInt(1, 4)
            for (i in x until min(x + run, width)) tops[i] = top
            x += run
        }
        return tops
    }

    private fun layer(tops: IntArray, colour: (x: Int, y: Int, top: Int) -> Int) {
        for (x in 0 until width) for (y in tops[x].coerceAtLeast(0) until height) set(x, y, colour(x, y, tops[x]))
    }

    private val snow: Int get() = tone(rgb(230, 222, 236), rgb(244, 248, 255), rgb(120, 132, 176))

    private fun haze(x: Int, y: Int, top: Int): Int {
        val lit = near(x, y, width * 0.30f) * max(light.glow, 0.25f)
        var c = mix(tone(rgb(62, 36, 84), rgb(122, 150, 186), rgb(26, 28, 56)), tone(rgb(150, 70, 84), rgb(170, 190, 214), rgb(60, 64, 110)), lit)
        if (y == top) c = mix(c, rim, 0.35f + lit * 0.6f)
        if (winter && y - top < 2) c = mix(snow, mix(snow, rim, 0.5f), lit)
        c = mix(c, tone(rgb(44, 28, 66), rgb(100, 128, 166), rgb(18, 20, 42)), ((y - top) / 30f).coerceIn(0f, 0.6f))
        return posterise(c, x, y, 10)
    }

    private fun middle(x: Int, y: Int, top: Int): Int {
        val lit = near(x, top, width * 0.34f) * max(light.glow, 0.3f)
        val block = ((x / 3) * 31 + (y / 3) * 17 + seed) % 5 - 2
        val base = if (winter) tone(rgb(40, 34, 62), rgb(176, 190, 212), rgb(22, 24, 44)) else tone(rgb(30, 20, 46), rgb(52, 84, 62), rgb(14, 14, 30))
        var c = rgb(r(base) + block, g(base) + block, b(base) + block)
        if (winter && y - top < 3) c = mix(snow, mix(snow, rim, 0.5f), lit * (1f - (y - top) * 0.25f))
        else if (y == top) c = mix(tone(rgb(58, 40, 62), rgb(104, 150, 84), rgb(30, 32, 56)), rim, lit)
        else if (y == top + 1) c = mix(c, rim, lit * 0.35f)
        val deep = if (winter) tone(rgb(20, 16, 36), rgb(120, 136, 166), rgb(10, 10, 22)) else tone(rgb(16, 11, 28), rgb(36, 60, 50), rgb(8, 8, 18))
        c = mix(c, deep, ((y - top) / 40f).coerceIn(0f, 0.7f))
        return posterise(c, x, y, 8)
    }

    private fun foreground(x: Int, y: Int, top: Int): Int {
        val block = ((x / 4) * 13 + (y / 4) * 29) % 3 - 1
        val earth = if (winter) tone(rgb(16, 14, 30), rgb(150, 166, 196), rgb(8, 8, 18)) else tone(rgb(11, 9, 20), rgb(30, 50, 34), rgb(6, 6, 14))
        return when (y - top) {
            0 -> if (winter) snow else tone(rgb(36, 46, 44), rgb(78, 122, 62), rgb(20, 26, 30))
            1 -> if (winter) mix(snow, earth, 0.4f) else tone(rgb(24, 30, 32), rgb(56, 94, 48), rgb(12, 16, 22))
            2 -> if (winter) mix(snow, earth, 0.75f) else rgb(r(earth) + block, g(earth) + block, b(earth) + block)
            else -> rgb(r(earth) + block, g(earth) + block, b(earth) + block)
        }
    }

    private fun mist(from: Int, to: Int, strength: Float = 0.5f) {
        val cool = tone(rgb(120, 72, 110), rgb(196, 210, 228), rgb(50, 56, 96))
        for (y in from until to) for (x in 0 until width) {
            val t = 1f - abs((y - (from + to) / 2f) / ((to - from) / 2f))
            val c = mix(cool, rim, near(x, y, width * 0.3f) * light.glow)
            blend(x, y, c, t * strength * 0.45f)
        }
    }

    private fun oaks(tops: IntArray) {
        var x = random.nextInt(4, 20)
        while (x < width - 8) {
            if (abs(x - bodyX) > 18 && random.nextFloat() < 0.55f) oak(x, tops[x])
            x += random.nextInt(10, 34)
        }
    }

    private fun oak(x: Int, ground: Int) {
        val trunk = tone(rgb(24, 16, 30), rgb(74, 54, 40), rgb(12, 10, 18))
        val leaf = tone(rgb(26, 24, 44), rgb(46, 92, 52), rgb(12, 14, 28))
        val speck = tone(rgb(32, 30, 52), rgb(60, 110, 60), rgb(16, 18, 34))
        val tall = random.nextInt(4, 7)
        for (y in ground - tall until ground) { set(x, y, trunk); set(x + 1, y, trunk) }
        val cy = ground - tall
        val shape = listOf(-3..4 to 0, -5..6 to 1, -5..6 to 2, -5..6 to 3, -4..5 to 4, -2..3 to 5, -1..2 to 6)
        shape.forEach { (span, dy) -> for (dx in span) set(x + dx, cy - dy, if (((x + dx) * 7 + dy * 3) % 5 == 0) speck else leaf) }
        shape.forEach { (span, dy) ->
            for (dx in span) {
                val lit = near(x + dx, cy - dy, width * 0.4f) * max(light.glow, 0.3f)
                val facing = if (x < bodyX) dx == span.last else dx == span.first
                if (facing || dy == shape.last().second) blend(x + dx, cy - dy, rim, lit * 0.8f)
            }
        }
    }

    private fun spruces(tops: IntArray) {
        var x = random.nextInt(4, 20)
        while (x < width - 8) {
            if (abs(x - bodyX) > 18 && random.nextFloat() < 0.6f) spruce(x, tops[x])
            x += random.nextInt(8, 26)
        }
    }

    private fun spruce(x: Int, ground: Int) {
        val needles = tone(rgb(20, 30, 46), rgb(34, 72, 62), rgb(10, 16, 28))
        val trunk = tone(rgb(24, 16, 30), rgb(70, 50, 38), rgb(12, 10, 18))
        set(x, ground - 1, trunk); set(x, ground - 2, trunk)
        var y = ground - 3
        listOf(4, 3, 2, 1, 0).forEach { half ->
            for (row in 0..2) for (dx in -(half + row)..(half + row)) set(x + dx, y - (2 - row), needles)
            for (dx in -(half + 2)..(half + 2)) if (abs(dx) >= half) set(x + dx, y, if (abs(dx) == half + 2) snow else needles)
            for (dx in -half..half) if (bayer(x + dx, y - 2) < 0.6f) set(x + dx, y - 2, snow)
            y -= 3
        }
        set(x, y + 1, snow)
    }

    private fun houses(tops: IntArray) {
        listOf(0.18f, 0.43f, 0.56f, 0.86f).forEach { share ->
            val x = (width * share).roundToInt()
            if (x + 16 >= width) return@forEach
            val ground = (x until x + 16).minOf { tops[it] }
            // The house stands on its highest ground, and stone fills down to the slope beneath, so nothing floats.
            val stone = tone(rgb(38, 34, 50), rgb(120, 118, 124), rgb(20, 18, 30))
            val joint = tone(rgb(30, 26, 40), rgb(96, 94, 100), rgb(14, 12, 22))
            for (dx in 0 until 15) for (y in ground + 2 until tops[x + dx] + 1) set(x + dx, y, if ((dx + y) % 4 == 0) joint else stone)
            house(x, ground, garland = winter && share == 0.43f)
        }
    }

    /** A cottage: walls, a pitched roof lit along its ridge, a chimney, one window and a door. */
    private fun house(x: Int, ground: Int, garland: Boolean) {
        val wall = tone(rgb(24, 16, 34), rgb(118, 88, 64), rgb(14, 10, 22))
        val beam = tone(rgb(34, 24, 44), rgb(84, 60, 44), rgb(20, 14, 30))
        val roof = tone(rgb(40, 22, 44), rgb(128, 62, 52), rgb(22, 14, 30))
        val w = 15
        val h = 7
        for (y in ground - h until ground + 2) for (dx in 0 until w) set(x + dx, y, if (dx == 0 || dx == w - 1 || y == ground - h) beam else wall)
        for (step in 0..7) for (dx in step - 1..w - step) set(x + dx, ground - h - 1 - step, roof)
        val lit = near(x + w / 2, ground - h, width * 0.4f) * max(light.glow, 0.3f)
        for (step in 0..7) {
            val edge = if (x < bodyX) x + w - step else x + step - 1
            blend(edge, ground - h - 1 - step, rim, 0.25f + lit * 0.6f)
        }
        for (y in ground - h - 9 until ground - h - 3) { set(x + 3, y, beam); set(x + 4, y, beam) }
        chimneys += Spot(x + 3, ground - h - 10)
        val wx = x + 9
        val wy = ground - h + 2
        if (light.dark) {
            for (gy in -3..5) for (gx in -3..5) {
                val d = max(abs(gx - 1f), abs(gy - 1f))
                if (d > 2f) blend(wx + gx, wy + gy, rgb(255, 160, 72), 0.18f / (d - 1f))
            }
            windows += Spot(wx, wy)
        }
        val pane = if (light.dark) rgb(255, 204, 112) else rgb(120, 150, 180)
        for (gy in 0..2) for (gx in 0..2) set(wx + gx, wy + gy, if (gx == 1 || gy == 1) beam else pane)
        for (gy in 0..3) { set(x + 3, ground - 4 + gy, rgb(14, 10, 20)); set(x + 4, ground - 4 + gy, rgb(14, 10, 20)) }
        if (!winter) return
        for (step in 0..7) for (dx in step - 1..w - step) if (bayer(x + dx, step) < 0.35f + step * 0.09f) set(x + dx, ground - h - 1 - step, snow)
        for (dx in -1..w) set(x + dx, ground - h - 2, snow)
        val icicles = Random(x)
        for (dx in 0 until w) if (icicles.nextFloat() < 0.45f) for (dy in 0 until icicles.nextInt(1, 4)) set(x + dx, ground - h + dy, tone(rgb(190, 214, 250), rgb(210, 230, 255), rgb(110, 130, 180)))
        if (garland) {
            val bulbs = intArrayOf(rgb(255, 80, 80), rgb(255, 210, 90), rgb(90, 220, 130), rgb(110, 160, 255))
            for (step in 0..7) {
                set(x + step - 1, ground - h - 1 - step, bulbs[step % 4])
                set(x + w - step, ground - h - 1 - step, bulbs[(step + 2) % 4])
            }
        }
    }

    private fun torches(tops: IntArray) {
        listOf(0.09f, 0.31f, 0.62f, 0.95f).forEach { share ->
            val x = (width * share).roundToInt().coerceAtMost(width - 1)
            val ground = tops[x]
            set(x, ground - 1, rgb(60, 40, 30)); set(x, ground - 2, rgb(60, 40, 30))
            if (!light.dark) { set(x, ground - 3, rgb(90, 70, 50)); return@forEach }
            set(x, ground - 3, rgb(255, 220, 130)); set(x, ground - 4, rgb(255, 160, 70))
            torches += Spot(x, ground - 3)
            for (gy in -6..6) for (gx in -6..6) {
                val d = max(abs(gx), abs(gy)).toFloat()
                if (d in 1.5f..6f && bayer(x + gx, ground - 3 + gy) < 0.5f / d * 2f) blend(x + gx, ground - 3 + gy, rgb(255, 150, 70), 0.3f / d * 2f)
            }
        }
    }

    private companion object {
        val BAYER = intArrayOf(0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5)

        fun c(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r shl 16) or (g shl 8) or b

        val DUSK = intArrayOf(c(9, 8, 30), c(18, 14, 46), c(36, 24, 70), c(72, 36, 86), c(122, 52, 88), c(178, 74, 82))
        val WINTER_DUSK = intArrayOf(c(6, 10, 30), c(12, 20, 48), c(24, 34, 76), c(52, 54, 106), c(108, 80, 130), c(184, 112, 140))
        val DAY = intArrayOf(c(40, 88, 170), c(62, 118, 196), c(92, 148, 214), c(124, 174, 226), c(156, 196, 234), c(186, 214, 240))
        val NIGHT = intArrayOf(c(4, 6, 18), c(8, 12, 32), c(14, 20, 48), c(22, 28, 64), c(32, 36, 78), c(44, 44, 90))
    }
}

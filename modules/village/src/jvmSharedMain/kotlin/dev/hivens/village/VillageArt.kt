package dev.hivens.village

import dev.hivens.pixelart.ArtCanvas
import dev.hivens.pixelart.Broadleaf
import dev.hivens.pixelart.Dressing
import dev.hivens.pixelart.Spruce
import dev.hivens.pixelart.TreeColours
import dev.hivens.pixelart.artHash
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

/** A point on one of the ground's layers, which the pointer shifts by different amounts. */
internal data class Mark(val x: Int, val y: Int, val depth: Int)

/** The ground's layers, back to front. */
internal object Depth {
    const val FAR = 0
    const val MID = 1
    const val NEAR = 2

    /** In front of the interface: what the source draws over it. */
    const val OVER = 3
}

/**
 * The village painted once for a [Light], in layers of [width] by [height] art pixels, ARGB and not premultiplied: the
 * sky with its stars and its sun or moon, the aurora apart so it can shimmer, the clouds apart so they can drift, and
 * the ground in three layers, far, middle and near, transparent above their hills, so the pointer can shift them apart,
 * and the shade the clouds throw on the ground, drifting with them. What moves is drawn over these by the scene from
 * what is kept here: the chimneys and the lit windows on the middle layer, the torches on the near one, the glints of
 * the snow, the ridges the wind blows snow off, the tops of the ground and the paths someone walks, the doors they go
 * in at, and the campfire's pit.
 */
internal class VillageLayers(
    val width: Int,
    val height: Int,
    val sky: IntArray,
    val aurora: IntArray?,
    val clouds: IntArray,
    val far: IntArray,
    val mid: IntArray,
    val near: IntArray,
    val cloudShade: IntArray,
    val chimneys: List<Spot>,
    val windows: List<Spot>,
    val torches: List<Spot>,
    val stars: List<Spot>,
    val glints: List<Mark>,
    val ridges: List<Mark>,
    val farTops: IntArray,
    val midTops: IntArray,
    val nearTops: IntArray,
    val paths: List<IntRange>,
    /** Where the houses stand on the middle layer, from wall to wall. */
    val homes: List<IntRange>,
    /** Fresh and settled snow as they look in this light, for the snow that piles up as it falls. */
    val freshSnow: Int,
    val settledSnow: Int,
    /** Where the campfire burns on the middle layer: the middle of its pit and the ground's top there, if there is room for one. */
    val campfire: Spot? = null,
    /** Each house's door on the middle layer: its left plank and the ground's top under it. The door is two planks wide and six high. */
    val doors: List<Spot> = emptyList(),
)

/** Paints [VillageLayers]. Deterministic for a [seed]: the same light gives the same village. */
internal class VillageArt(private val width: Int, private val height: Int, private val light: Light, private val seed: Int = 7) {

    // Each thing scattered at random draws from dice of its own, so how many stars the light shows never reshuffles the
    // clouds or the woods: the village is laid out the same whatever the hour and wherever the sun is dragged.
    // What stands on the ground, trees, houses, the fire's pit, is lit from one side whatever the hour, as pixel art
    // lights its sprites, so nothing turns about as the sun crosses the sky. The ground's slopes and the shadows cast on
    // it are what follow the sun.
    private val litFromRight = false

    private val starDice = Random(seed)
    private val cloudDice = Random(seed * 31 + 1)
    private val woodDice = Random(seed * 31 + 2)
    private val winter = light.winter
    private val bodyX = (width * light.bodyX).roundToInt()
    private val bodyY = (height * light.bodyY).roundToInt()
    private val horizon = (height * Light.HORIZON).roundToInt()

    private val chimneys = ArrayList<Spot>()
    private val windows = ArrayList<Spot>()
    private val torches = ArrayList<Spot>()
    private val twinkling = ArrayList<Spot>()
    private val glints = ArrayList<Mark>()
    private val cloudSpans = ArrayList<IntRange>()
    private val walkways = ArrayList<IntRange>()

    /** Which of the ground's layers is being painted, for what is kept per layer. */
    private var depth = Depth.FAR

    fun paint(): VillageLayers {
        val size = width * height
        val sky = IntArray(size)
        on(sky) { sky(); stars(); body() }
        val aurora = if (winter && light.night > 0.15f) IntArray(size).also { on(it) { aurora() } } else null
        val clouds = IntArray(size)
        on(clouds) { clouds() }
        val farLayer = IntArray(size)
        val midLayer = IntArray(size)
        val nearLayer = IntArray(size)
        val near = hills(base = height - 22, amplitude = 8f, step = 2, seed = 29, smooth = true)
        val mid = hills(base = horizon + 22, amplitude = 18f, step = 3, seed = 11, smooth = true)
        val far = hills(base = horizon - 4, amplitude = 14f, step = 2, seed = 3)
        on(farLayer) {
            depth = Depth.FAR
            layer(far) { x, y, top -> haze(x, y, top) }
            farWoods(far)
            mist(horizon - 10, horizon + 12)
        }
        lateinit var homes: List<Home>
        var pit: Spot? = null
        on(midLayer) {
            depth = Depth.MID
            homes = homesteads(mid)
            pit = firePit(mid, homes)
            layer(mid) { x, y, top -> middle(x, y, top, mid) }
            homes.forEach { retainingWalls(it, mid) }
            paths(mid, homes)
            pit?.let { campfirePit(it) }
            val trees = woods(mid, homes, pit)
            // Shadows go down first, so whatever stands beside a shadow is painted over it.
            trees.forEach { castShadow(mid, it.x - it.reach / 2, it.x + it.reach / 2, it.height) }
            homes.forEach { castShadow(mid, it.x, it.x + HOUSE_W - 1, 17) }
            trees.forEach { it.paint(canvas) }
            trees.filter { it.dressed && light.dark }.forEach { lightsOnSnow(it, mid) }
            homes.forEach { house(it.x, it.level, garland = it.festive) }
            mist(horizon + 30, horizon + 46, strength = 0.30f)
        }
        on(nearLayer) {
            depth = Depth.NEAR
            layer(near) { x, y, top -> foreground(x, y, top, near) }
            val edges = edgeTrees(near)
            edges.forEach { castShadow(near, it.x - it.reach / 2, it.x + it.reach / 2, it.height) }
            edges.forEach { it.paint(canvas) }
            torches(near)
        }
        val shade = IntArray(size)
        on(shade) { cloudShadows() }
        val ridges = ridges(mid, Depth.MID) + ridges(near, Depth.NEAR)
        return VillageLayers(
            width, height, sky, aurora, clouds, farLayer, midLayer, nearLayer, shade, chimneys, windows, torches, twinkling,
            glints, ridges, far, mid, near, walkways, homes.map { it.x - 1..it.x + HOUSE_W }, snowy(FRESH), snowy(rgb(214, 224, 244)),
            pit, homes.map { Spot(it.x + 3, it.level) },
        )
    }

    /** The crests of a layer's hills, where the wind lifts snow off: the highest point of each stretch. */
    private fun ridges(tops: IntArray, depth: Int): List<Mark> =
        (6 until width - 6 step 4).mapNotNull { x ->
            val crest = (x - 6..x + 6).minByOrNull { tops[it] } ?: return@mapNotNull null
            if (crest == x) Mark(x, tops[x], depth) else null
        }

    /**
     * The shade each cloud throws on the ground: a soft oval somewhere on the hills under it, its edge dithered, laid
     * out across the width the clouds drift round so it can drift with them. Transparent elsewhere, and the scene keeps it
     * to the ground.
     */
    private fun cloudShadows() {
        val r = Random(seed + 77)
        val colour = if (winter) rgb(60, 80, 140) else rgb(16, 34, 40)
        cloudSpans.forEach { span ->
            val cx = (span.first + span.last) / 2f
            val half = (span.last - span.first) * 0.55f + 2f
            val cy = horizon + 6 + r.nextInt(0, (height - horizon - 10).coerceAtLeast(1))
            val halfHeight = 3f + half * 0.16f
            for (y in (cy - halfHeight).toInt()..(cy + halfHeight).toInt()) for (x in (cx - half).toInt()..(cx + half).toInt()) {
                val dx = (x - cx) / half
                val dy = (y - cy) / halfHeight
                val d = dx * dx + dy * dy
                if (d > 1f) continue
                if (bayer(x, y) < ((1f - d) * 3f).coerceIn(0f, 1f)) set(Math.floorMod(x, width), y, colour)
            }
        }
    }

    /** The festive tree's lights thrown on the snow round its foot: coloured specks fading away from the trunk. */
    private fun lightsOnSnow(tree: Planted, tops: IntArray) {
        val colours = intArrayOf(rgb(255, 90, 90), rgb(255, 210, 100), rgb(110, 160, 255), rgb(255, 120, 170))
        for (dx in -tree.reach - 4..tree.reach + 4) {
            val x = tree.x + dx
            if (x !in 0 until width) continue
            val fade = 1f - abs(dx) / (tree.reach + 5f)
            for (k in 0..2) if (artHash(x, k, 31) < fade * 0.5f) blend(x, tops[x] + k, colours[(artHash(x, k, 32) * 4).toInt().coerceAtMost(3)], 0.3f * fade)
        }
    }

    // ── Drawing on one layer ──────────────────────────────────────────────────

    private var px = IntArray(0)

    /** The painters of trees draw through this onto whichever layer is current. */
    private val canvas = object : ArtCanvas {
        override fun plot(x: Int, y: Int, argb: Int) = set(x, y, argb)
        override fun blend(x: Int, y: Int, argb: Int, alpha: Float) = this@VillageArt.blend(x, y, argb, alpha)
    }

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
            val x = starDice.nextInt(width)
            val y = starDice.nextInt((horizon * 0.62f).toInt())
            val bright = starDice.nextFloat()
            val fade = (1f - y / (horizon * 0.62f)) * shown
            if (near(x, y, width * 0.3f) > 0.25f) return@repeat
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
            var x = cloudDice.nextInt(-40, 0)
            while (x < width) {
                val length = cloudDice.nextInt(22, 70)
                val y0 = (cy + cloudDice.nextInt(-6, 7)).toInt()
                if (cloudDice.nextFloat() < density) cloud(x, y0, length, band)
                x += length + cloudDice.nextInt(14, 52)
            }
        }
    }

    /**
     * One cumulus: a row of overlapping puffs of different sizes over a base, [length] art pixels wide with its base on
     * [base], and under the base a row of small lobes hanging down, so the underside is as lumpy as the top. Lit from
     * above towards the light, a mid tone through the body, shade along the base, a crease of shade between the lobes,
     * and the lobes' undersides caught by the light thrown back off the ground. Edges dithered so it reads soft.
     */
    private fun cloud(x0: Int, base: Int, length: Int, band: Int) {
        class Puff(val x: Float, val y: Float, val r: Float)
        val puffs = ArrayList<Puff>()
        var x = x0 + 3f
        while (x < x0 + length - 3) {
            val middle = 1f - abs((x - x0) / length - 0.5f) * 2f
            val r = 3f + cloudDice.nextFloat() * 3f + middle * 6f
            puffs += Puff(x, base - r * 0.55f, r)
            x += r * (0.7f + cloudDice.nextFloat() * 0.5f)
        }
        if (puffs.isEmpty()) return
        val lobes = ArrayList<Puff>()
        x = puffs.first().x - puffs.first().r * 0.4f
        val lobesEnd = puffs.last().x + puffs.last().r * 0.4f
        var big = cloudDice.nextBoolean()
        while (x < lobesEnd) {
            val r = if (big) 4f + cloudDice.nextFloat() * 1.8f else 2.6f + cloudDice.nextFloat() * 1.2f
            lobes += Puff(x + r * 0.6f, base - r * 0.15f, r)
            x += r * (1.05f + cloudDice.nextFloat() * 0.5f)
            big = !big
        }
        val left = (puffs.minOf { it.x - it.r }).toInt() - 1
        val right = (puffs.maxOf { it.x + it.r }).toInt() + 1
        val top = (puffs.minOf { it.y - it.r }).toInt() - 1
        val bottom = base + 8
        cloudSpans += left..right
        val highlight = if (light.moon) rgb(150, 162, 206) else tone(if (winter) rgb(250, 206, 196) else rgb(255, 190, 150), rgb(252, 253, 255), rgb(150, 162, 206))
        val body = tone(if (winter) rgb(120, 104, 150) else rgb(132, 84, 118), rgb(226, 232, 242), rgb(52, 56, 90))
        val shade = tone(if (winter) rgb(66, 64, 112) else rgb(72, 44, 90), rgb(176, 188, 210), rgb(28, 30, 56))
        val crease = tone(if (winter) rgb(52, 48, 92) else rgb(58, 34, 74), rgb(150, 164, 192), rgb(20, 22, 44))
        // The light the ground throws back: off snow it is bright and cool, off fields warmer and dimmer.
        val bounce = tone(if (winter) rgb(170, 140, 182) else rgb(170, 110, 120), if (winter) rgb(214, 224, 244) else rgb(214, 212, 198), rgb(78, 86, 128))
        val towardsLight = if (x0 + length / 2 < bodyX) 1f else -1f
        for (y in top..bottom) for (xx in left..right) {
            // How far inside the body this pixel is: the deepest it sits in any puff, cut flat along the base.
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
            // And how far inside a lobe beneath it.
            var lobeDepth = Float.NEGATIVE_INFINITY
            var lobeDown = 0f
            for (l in lobes) {
                val dx = xx - l.x
                val dy = y - l.y
                val d = l.r - sqrt(dx * dx + dy * dy)
                if (d > lobeDepth) {
                    lobeDepth = d
                    lobeDown = dy / l.r
                }
            }
            // Lobes hang only under the body, never out past its ends.
            if (xx < left + 3 || xx > right - 3) lobeDepth = min(lobeDepth, 0.5f)
            val inside = max(depth, lobeDepth)
            if (inside < 0f) continue
            // The rim is dithered rather than cut, which gives the cloud its fluff.
            if (inside < 1f && bayer(xx, y) > inside) continue
            val heightShare = ((base - y).toFloat() / (base - top).coerceAtLeast(1)).coerceIn(0f, 1f)
            var c = mix(shade, body, (heightShare * 1.6f).coerceIn(0f, 1f))
            if (lift > 0.35f && depth >= lobeDepth) c = mix(c, highlight, ((lift - 0.35f) * 1.8f).coerceIn(0f, 1f) * (0.55f + light.glow * 0.45f))
            val warmBelow = near(xx, bodyY, width * 0.32f) * light.glow
            if (lobeDepth > depth) {
                c = shade
                if (lobeDown > 0.25f && lobeDepth < 1.8f) c = mix(shade, bounce, 0.5f + warmBelow * 0.3f)
                else if (lobeDown < -0.2f && lobeDepth < 1.2f) c = mix(shade, crease, 0.6f)
            } else if (y >= base - 1 && lobeDepth > -1.5f) {
                c = mix(c, crease, 0.55f)
            }
            if (base - y < 2 && lobeDepth <= depth) c = mix(c, highlight, warmBelow * 0.5f)
            c = mix(c, shade, band * 0.06f)
            // The clouds drift round the painting's width, so one across its edge goes on at the other side.
            set(Math.floorMod(xx, width), y, posterise(c, xx, y, 10))
        }
    }

    // ── Ground ────────────────────────────────────────────────────────────────

    /**
     * A line of hilltops across the width. Stepped by [step] as a far ridge reads best, and [smooth] eases the steps into
     * slopes of single pixels, for the nearer hills whose layers of snow would otherwise break into columns.
     */
    private fun hills(base: Int, amplitude: Float, step: Int, seed: Int, smooth: Boolean = false): IntArray {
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
        if (!smooth) return tops
        var eased = tops.map { it.toFloat() }.toFloatArray()
        repeat(3) {
            val next = FloatArray(width)
            for (i in 0 until width) {
                var sum = 0f
                for (k in -3..3) sum += eased[(i + k).coerceIn(0, width - 1)]
                next[i] = sum / 7f
            }
            eased = next
        }
        return IntArray(width) { eased[it].roundToInt() }
    }

    private fun layer(tops: IntArray, colour: (x: Int, y: Int, top: Int) -> Int) {
        for (x in 0 until width) for (y in tops[x].coerceAtLeast(0) until height) set(x, y, colour(x, y, tops[x]))
    }

    private val snow: Int get() = snowy(FRESH)

    /** A snow colour given as it looks at noon, as it looks in the light of the moment: lilac at dusk, blue at night. */
    private fun snowy(day: Int): Int = tone(mix(day, rgb(196, 168, 204), 0.5f), day, mix(day, rgb(10, 30, 96), 0.55f))

    /** A green or a brown given as it looks at noon, as it looks in the light of the moment. */
    private fun shaded(day: Int): Int = tone(mix(day, rgb(40, 26, 60), 0.62f), day, mix(day, rgb(6, 10, 24), 0.78f))

    /** How much of the ground at [x] faces the sun or the moon, from -1 turned away to 1 facing it, read off its slope. */
    private fun facing(tops: IntArray, x: Int): Float {
        val left = tops[(x - 2).coerceAtLeast(0)]
        val right = tops[(x + 2).coerceAtMost(width - 1)]
        val toLight = if (bodyX > x) 1f else -1f
        return ((right - left) / 4f * toLight).coerceIn(-1f, 1f)
    }

    /** The cool of a shadow on snow, and the light that falls on a slope facing the sun. */
    private val coolShade: Int get() = tone(rgb(84, 60, 124), rgb(150, 170, 218), rgb(20, 26, 66))

    /**
     * Snow in the layers it fell in, [d] pixels under the surface: fresh powder on top that glints, a thin crust, packed
     * snow, a line of ice, older grainy snow, and wet snow thawing into the ground beneath ([underground]). The lines
     * between the layers wander, as drifts settle unevenly.
     */
    private fun strata(x: Int, y: Int, d: Int, lit: Float, face: Float): Int {
        fun wander(k: Int) = (sin(x * 0.23f + k * 1.9f) * 0.8f + sin(x * 0.071f + k * 2.7f) * 1.2f).roundToInt()
        val fresh = (2 + wander(0)).coerceAtLeast(1)
        val packed = fresh + 1 + (5 + wander(1)).coerceAtLeast(3)
        val old = packed + 1 + (6 + wander(2)).coerceAtLeast(3)
        val thaw = old + (5 + wander(3)).coerceAtLeast(3)
        var c = when {
            d < fresh -> snowy(FRESH)
            d == fresh -> snowy(CRUST)
            d < packed -> snowy(PACKED)
            d == packed -> snowy(ICE)
            // The wet layer's top is ragged where meltwater soaked up into the old snow, and so is the earth's.
            d < thaw - 1 - (artHash(x, 7, 2) * 2.6f).toInt() -> snowy(OLD)
            d < thaw + (if (artHash(x, 8, 2) > 0.7f) 1 else 0) -> snowy(WET)
            else -> underground(x, y, d - thaw)
        }
        if (d < thaw) {
            if (face > 0f) c = mix(c, rim, face * 0.22f * (0.4f + light.glow))
            if (face < 0f) c = mix(c, coolShade, -face * 0.35f)
            if (d < fresh) c = mix(c, mix(snow, rim, 0.5f), lit)
        }
        // Glints in the fresh snow: kept for the scene to flash one by one rather than painted in.
        if (d == 0 && artHash(x, y, 5) > 0.965f && (light.day > 0.2f || light.moon)) glints += Mark(x, y, depth)
        return c
    }

    /**
     * The hill under its cover, [s] pixels below where the cover ends: turf with roots in it, frosted in winter, then
     * earth with pebbles and a streak of clay, then stone in blocks with ore in it, coal, iron, copper and now and then
     * gold. Each layer's floor wanders, and all of it darkens the deeper it lies.
     */
    private fun underground(x: Int, y: Int, s: Int): Int {
        fun wander(k: Int) = (sin(x * 0.19f + k * 2.3f) * 1.1f + sin(x * 0.053f + k * 1.7f) * 1.6f).roundToInt()
        // In winter the ground under the snow is frozen into it first: soil and old snow in pockets, then frozen earth.
        val frozen = if (winter) (4 + wander(7)).coerceAtLeast(2) else 0
        val turf = frozen + (3 + wander(4)).coerceAtLeast(2)
        val earthEnd = turf + (10 + wander(5) * 2).coerceAtLeast(5)
        val clayAt = turf + (earthEnd - turf) / 2 + wander(6)
        var c = when {
            s < frozen -> if (artHash(x, y, 80) < 0.55f - s * 0.1f) snowy(OLD) else snowy(rgb(132, 118, 112))
            s < turf -> when {
                winter && artHash(x, y, 81) > 0.88f -> snowy(ICE)
                artHash(x, y, 82) > 0.9f -> shaded(rgb(118, 86, 58))
                else -> shaded(rgb(66, 48, 40))
            }
            s < earthEnd -> when {
                s == clayAt && artHash(x / 3, 0, 83) > 0.3f -> shaded(rgb(150, 108, 74))
                artHash(x / 2, y / 2, 84) > 0.93f -> shaded(rgb(146, 140, 144))
                else -> shaded(rgb(108, 80, 60))
            }
            else -> stone(x, y)
        }
        // Frozen ground is greyer and colder than summer's.
        if (winter && s >= frozen) c = mix(c, snowy(rgb(120, 126, 150)), 0.3f)
        c = mix(c, shaded(rgb(20, 16, 24)), (s / 45f).coerceIn(0f, 0.55f))
        return posterise(c, x, y, 8)
    }

    /** Stone in blocks a shade lighter or darker each, a joint here and there, and ore in small clusters. */
    private fun stone(x: Int, y: Int): Int {
        val block = artHash(x / 4, y / 3, 85) - 0.5f
        var c = if (block > 0f) mix(shaded(rgb(122, 120, 128)), shaded(rgb(150, 148, 156)), block) else mix(shaded(rgb(122, 120, 128)), shaded(rgb(92, 90, 100)), -block)
        val joint = (y % 3 == 0 && artHash(x / 4, y / 3, 86) > 0.55f) || (x % 4 == 0 && artHash(x / 4, y / 3, 87) > 0.65f)
        if (joint) c = shaded(rgb(84, 82, 92))
        if (artHash(x / 3, y / 3, 88) > 0.94f && artHash(x, y, 89) > 0.35f) {
            val kind = artHash(x / 3, y / 3, 90)
            c = when {
                kind < 0.45f -> shaded(rgb(36, 34, 40))
                kind < 0.75f -> shaded(rgb(196, 148, 118))
                kind < 0.93f -> shaded(rgb(204, 116, 72))
                else -> shaded(rgb(240, 200, 84))
            }
        }
        return c
    }

    private fun haze(x: Int, y: Int, top: Int): Int {
        val lit = near(x, y, width * 0.30f) * max(light.glow, 0.25f)
        var c = mix(tone(rgb(62, 36, 84), rgb(122, 150, 186), rgb(26, 28, 56)), tone(rgb(150, 70, 84), rgb(170, 190, 214), rgb(60, 64, 110)), lit)
        if (y == top) c = mix(c, rim, 0.35f + lit * 0.6f)
        if (winter && y - top < 2) c = mix(snow, mix(snow, rim, 0.5f), lit)
        c = mix(c, tone(rgb(44, 28, 66), rgb(100, 128, 166), rgb(18, 20, 42)), ((y - top) / 30f).coerceIn(0f, 0.6f))
        return posterise(c, x, y, 10)
    }

    /**
     * Woods on the far hills: a ragged treeline along the ridge where the groves are, spruces so close they merge, each a
     * short cone, dark against the haze but paler than the near trees, a tip of snow on each in winter. Never a tree
     * alone out of a grove: on so few pixels a lone narrow spruce reads as a rocket on its pad.
     */
    private fun farWoods(tops: IntArray) {
        val r = Random(seed + 41)
        val dark = tone(rgb(34, 22, 56), rgb(60, 88, 104), rgb(12, 14, 34))
        var x = r.nextInt(0, 8)
        while (x < width) {
            val grove = sin(x / width.toFloat() * 17f + 0.7f) + sin(x / width.toFloat() * 6f + 2f)
            val tall = r.nextInt(3, 7)
            val step = r.nextInt(2, 4)
            if (grove > 0.7f) {
                // Standing a little into the slope, so neighbouring cones overlap at their feet.
                val ground = tops[x.coerceIn(0, width - 1)] + 2
                for (k in 0 until tall) {
                    val half = (k * 0.7f).roundToInt().coerceAtMost(3)
                    for (dx in -half..half) {
                        val px = x + dx
                        val py = ground - tall + k
                        if (px !in 0 until width || py >= tops[px] + 2) continue
                        var c = mix(haze(px, py, tops[px]), dark, 0.62f)
                        if (winter && k == 0) c = mix(c, snow, 0.7f)
                        set(px, py, c)
                    }
                }
            }
            x += if (grove > 0.7f) step else 3
        }
    }

    /** The middle hills: in winter snow in its layers over the frozen ground, the rest of the year a grassy slope. */
    private fun middle(x: Int, y: Int, top: Int, tops: IntArray): Int {
        val lit = near(x, top, width * 0.34f) * max(light.glow, 0.3f)
        if (winter) return strata(x, y, y - top, lit, facing(tops, x))
        val block = ((x / 3) * 31 + (y / 3) * 17 + seed) % 5 - 2
        val base = tone(rgb(30, 20, 46), rgb(52, 84, 62), rgb(14, 14, 30))
        var c = rgb(r(base) + block, g(base) + block, b(base) + block)
        c = mix(c, tone(rgb(16, 11, 28), rgb(36, 60, 50), rgb(8, 8, 18)), ((y - top) / 40f).coerceIn(0f, 0.7f))
        if (y == top) c = mix(tone(rgb(58, 40, 62), rgb(104, 150, 84), rgb(30, 32, 56)), rim, lit)
        else if (y == top + 1) c = mix(c, rim, lit * 0.35f)
        return posterise(c, x, y, 8)
    }

    /** The near hills: in winter snow in its layers over the frozen ground, the rest of the year turf over dark earth. */
    private fun foreground(x: Int, y: Int, top: Int, tops: IntArray): Int {
        if (winter) {
            val lit = near(x, top, width * 0.34f) * max(light.glow, 0.3f)
            return strata(x, y, y - top, lit, facing(tops, x))
        }
        val block = ((x / 4) * 13 + (y / 4) * 29) % 3 - 1
        val earth = tone(rgb(11, 9, 20), rgb(30, 50, 34), rgb(6, 6, 14))
        return when (y - top) {
            0 -> tone(rgb(36, 46, 44), rgb(78, 122, 62), rgb(20, 26, 30))
            1 -> tone(rgb(24, 30, 32), rgb(56, 94, 48), rgb(12, 16, 22))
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

    // ── What stands on the ground ─────────────────────────────────────────────

    /** Where a house stands: its left edge, the level its yard was cut to, its yard's ends, and whether it is dressed up. */
    private class Home(val x: Int, val level: Int, val yardFrom: Int, val yardTo: Int, val festive: Boolean, val walls: List<Pair<Int, Int>>)

    /** A tree to paint, where, and how far its shadow reaches. */
    private class Planted(val x: Int, val ground: Int, val height: Int, val reach: Int, val dressed: Boolean = false, private val draw: (ArtCanvas, Int, Int) -> Unit) {
        fun paint(canvas: ArtCanvas) = draw(canvas, x, ground)
    }

    /**
     * Picks a spot for each house near where it is wanted, the flattest stretch within reach, and cuts the hill there
     * into a level yard: the ground either side eased into it, or, where the drop is too steep to ease, held up by a
     * stone wall. Changes [tops] in place.
     */
    private fun homesteads(tops: IntArray): List<Home> {
        val original = tops.copyOf()
        return HOMES.mapNotNull { share ->
            val festive = light.festive && share == FESTIVE_HOME
            val before = 3
            val after = if (festive) 18 else 4
            val wanted = (width * share).roundToInt()
            val x = (wanted - 16..wanted + 16)
                .filter { it - before - 8 >= 0 && it + HOUSE_W + after + 8 < width }
                .minByOrNull { s -> (s - before until s + HOUSE_W + after).let { span -> span.maxOf { original[it] } - span.minOf { original[it] } } * 4 + abs(s - wanted) }
                ?: return@mapNotNull null
            val yardFrom = x - before
            val yardTo = x + HOUSE_W + after
            val level = (yardFrom until yardTo).map { original[it] }.sorted().let { it[it.size / 2] }
            for (i in yardFrom until yardTo) tops[i] = level
            val walls = ArrayList<Pair<Int, Int>>()
            // Either end: eased into the hill when the step is small, a stone wall when the yard stands above a drop.
            for ((edge, out) in listOf(yardFrom - 1 to -1, yardTo to 1)) {
                val drop = original[edge] - level
                if (drop > 4) {
                    walls += (if (out < 0) yardFrom else yardTo - 1) to original[edge]
                } else {
                    for (k in 0 until 6) {
                        val i = edge + out * k
                        tops[i] = (level + (original[i] - level) * (k + 1) / 7f).roundToInt()
                    }
                }
            }
            Home(x, level, yardFrom, yardTo, festive, walls)
        }
    }

    /**
     * A spot for the campfire near where it is wanted, clear of the yards, on the flattest stretch within reach, cut level
     * for the pit and a log to sit on and eased into the hill either side. Changes [tops] in place.
     */
    private fun firePit(tops: IntArray, homes: List<Home>): Spot? {
        val original = tops.copyOf()
        val half = 8
        val wanted = (width * CAMPFIRE).roundToInt()
        val x = (wanted - 14..wanted + 14)
            .filter { s -> s - half - 7 >= 0 && s + half + 7 < width && homes.none { s + half + 4 >= it.yardFrom && s - half - 4 <= it.yardTo } }
            .minByOrNull { s -> (s - half..s + half).let { span -> span.maxOf { original[it] } - span.minOf { original[it] } } * 4 + abs(s - wanted) }
            ?: return null
        val level = (x - half..x + half).map { original[it] }.sorted().let { it[it.size / 2] }
        for (i in x - half..x + half) tops[i] = level
        for ((edge, out) in listOf(x - half - 1 to -1, x + half + 1 to 1)) {
            for (k in 0 until 6) {
                val i = edge + out * k
                tops[i] = (level + (original[i] - level) * (k + 1) / 7f).roundToInt()
            }
        }
        return Spot(x, level)
    }

    /**
     * The campfire's pit, as it stands whether it burns or not: a ring of stones, the two ends a stone higher, charred logs
     * leant together in it over ash, the snow round it thawed and trodden, and a log beside it to sit on. The fire itself
     * is the scene's to draw.
     */
    private fun campfirePit(pit: Spot) {
        val x = pit.x
        val g = pit.y
        if (winter) {
            // Thawed and trodden round the fire, wettest nearest it.
            for (dx in -8..8) {
                val wet = 1f - abs(dx) / 9f
                set(x + dx, g, mix(snowy(PACKED), snowy(WET), wet))
                if (bayer(x + dx, g + 1) < wet) set(x + dx, g + 1, snowy(WET))
            }
        }
        val ash = shaded(rgb(96, 90, 92))
        val char = shaded(rgb(44, 34, 34))
        for (dx in -3..3) set(x + dx, g, if (artHash(x + dx, g, 61) > 0.5f) ash else mix(ash, char, 0.5f))
        val sunRight = litFromRight
        val stone = shaded(rgb(132, 128, 138))
        val stoneDark = shaded(rgb(84, 80, 92))
        val stoneLit = mix(shaded(rgb(170, 166, 174)), rim, 0.25f + light.glow * 0.3f)
        // Stones two pixels wide, each lit on the side facing the light and dark where it meets the next.
        fun stoneAt(left: Int, y: Int) {
            set(left, y, if (sunRight) stone else stoneLit)
            set(left + 1, y, if (sunRight) stoneLit else stone)
            set(if (sunRight) left else left + 1, y + 1, stoneDark)
        }
        for (left in intArrayOf(-6, -4, -2, 0, 2, 4)) stoneAt(x + left, g - 1)
        for (left in intArrayOf(-6, 4)) stoneAt(x + left, g - 2)
        // The logs: one across the pit, two leant together over it into a little tent, charred where they meet.
        val bark = shaded(rgb(102, 70, 48))
        val barkDark = shaded(rgb(62, 42, 32))
        for (dx in -2..2) set(x + dx, g - 2, if (abs(dx) == 2) char else bark)
        set(x - 2, g - 3, if (sunRight) barkDark else bark); set(x - 1, g - 4, barkDark)
        set(x + 2, g - 3, if (sunRight) bark else barkDark); set(x + 1, g - 4, barkDark)
        set(x, g - 5, char)
        // The stones at the ends keep a pinch of snow on top, out of the fire's reach.
        if (winter) { set(x - 6, g - 3, snowy(PACKED)); set(x + 5, g - 3, snowy(PACKED)) }
        // A log to sit on, its cut end pale, with snow along its top in winter.
        val seat = x + 6
        for (dx in 0..2) { set(seat + dx, g - 1, bark); set(seat + dx, g - 2, if (dx == 2) shaded(rgb(176, 140, 96)) else barkDark) }
        if (winter) for (dx in 0..2) set(seat + dx, g - 3, snowy(if (dx == 1) FRESH else PACKED))
    }

    /** The stone face of a yard where it stands above the slope, from the yard's level down to the ground below. */
    private fun retainingWalls(home: Home, tops: IntArray) {
        val stone = shaded(rgb(126, 124, 132))
        val joint = shaded(rgb(92, 90, 100))
        home.walls.forEach { (x, below) ->
            for (y in home.level + 1..below + 1) for (dx in 0..1) {
                val xx = x + (if (x <= home.x) dx else -dx)
                set(xx, y, if ((y + (if (y / 2 % 2 == 0) 0 else 1)) % 3 == 0 || dx == 1 && y % 2 == 0) joint else stone)
            }
            for (y in home.level + 1..below) for (dx in 2..3) {
                val xx = x + (if (x <= home.x) -dx + 1 else dx - 1)
                if (xx in 0 until width && y >= tops[xx]) continue
                set(xx, y, if (y % 2 == 0) stone else joint)
            }
        }
    }

    /** A trodden path along the surface between neighbouring houses, and out of each door. */
    private fun paths(tops: IntArray, homes: List<Home>) {
        val trodden = if (winter) snowy(rgb(196, 206, 228)) else shaded(rgb(120, 98, 70))
        val worn = if (winter) snowy(rgb(172, 184, 212)) else shaded(rgb(96, 76, 56))
        fun tread(from: Int, to: Int) {
            for (x in min(from, to)..max(from, to)) {
                if (x !in 0 until width) continue
                val y = tops[x]
                if (artHash(x, 1, 17) > 0.2f) set(x, y, trodden)
                if (x % 3 != 0) set(x, y + 1, worn)
            }
        }
        homes.forEach { tread(it.x + 2, it.x + 6) }
        homes.zipWithNext().forEach { (a, b) ->
            if (b.x - a.x < width * 0.32f) {
                tread(a.x + 4, b.x + 3)
                walkways += a.x + 4..b.x + 3
            }
        }
    }

    private fun spruceColours(haze: Float = 0f): TreeColours {
        val far = tone(rgb(62, 36, 84), rgb(130, 156, 190), rgb(26, 28, 56))
        fun leaf(day: Int) = mix(shaded(day), far, haze)
        return TreeColours(
            leaves = intArrayOf(leaf(rgb(18, 40, 44)), leaf(rgb(28, 64, 58)), leaf(rgb(40, 90, 70)), leaf(rgb(58, 120, 84)), mix(leaf(rgb(104, 158, 110)), rim, light.glow * 0.45f)),
            snow = intArrayOf(mix(snowy(FRESH), rim, light.glow * 0.3f), snowy(rgb(222, 230, 246)), snowy(rgb(184, 198, 230))),
            bark = intArrayOf(shaded(rgb(110, 78, 56)), shaded(rgb(66, 46, 38))),
        )
    }

    private fun oakColours(): TreeColours = TreeColours(
        leaves = intArrayOf(shaded(rgb(24, 46, 34)), shaded(rgb(36, 72, 44)), shaded(rgb(52, 98, 54)), shaded(rgb(76, 130, 66)), mix(shaded(rgb(126, 170, 88)), rim, light.glow * 0.45f)),
        snow = intArrayOf(snow, snow, snow),
        bark = intArrayOf(shaded(rgb(104, 78, 58)), shaded(rgb(60, 44, 36))),
    )

    /**
     * Trees on the middle hills, in groves rather than evenly spread: spruces in winter, broadleaves the rest of the
     * year, none in the yards. In winter one spruce in the festive yard is dressed up.
     */
    private fun woods(tops: IntArray, homes: List<Home>, pit: Spot?): List<Planted> {
        val trees = ArrayList<Planted>()
        val spruces = spruceColours(haze = 0.12f)
        val oaks = oakColours()
        var x = woodDice.nextInt(2, 10)
        while (x < width - 4) {
            val grove = (0.5f + 0.35f * sin(x / width.toFloat() * 13f + 1.3f) + 0.25f * sin(x / width.toFloat() * 31f + 4f)).coerceIn(0f, 1f)
            val inYard = homes.any { x in it.yardFrom - 3..it.yardTo + 2 } || pit != null && abs(x - pit.x) < 12
            if (!inYard && woodDice.nextFloat() < grove * 1.1f) {
                val tall = woodDice.nextInt(9, 14) + (grove * 8).toInt() + woodDice.nextInt(0, 3)
                val seedHere = x * 7 + 3
                val fromRight = litFromRight
                trees += if (winter) {
                    val spruce = Spruce(tall, spruces, fromRight, snowy = true, seed = seedHere, slim = 0.32f + woodDice.nextFloat() * 0.1f)
                    Planted(x, tops[x], tall, spruce.reach) { c, px, py -> spruce.paint(c, px, py) }
                } else {
                    val oak = Broadleaf(tall, oaks, fromRight, seedHere)
                    Planted(x, tops[x], tall, oak.reach) { c, px, py -> oak.paint(c, px, py) }
                }
            }
            x += if (grove > 0.55f) woodDice.nextInt(4, 9) else woodDice.nextInt(10, 24)
        }
        homes.filter { it.festive }.forEach { home ->
            val at = home.x + HOUSE_W + 9
            val dressing = Dressing(
                baubles = intArrayOf(rgb(230, 60, 60), rgb(255, 200, 80), rgb(80, 130, 240), rgb(250, 100, 150)),
                garland = rgb(236, 210, 120),
                star = rgb(255, 214, 90),
                lit = light.dark,
            )
            val tree = Spruce(24, spruceColours(), litFromRight, snowy = true, seed = 99, slim = 0.4f, dressing = dressing)
            trees += Planted(at, home.level, 24, tree.reach, dressed = true) { c, px, py -> tree.paint(c, px, py) }
        }
        // Taller trees last, so the near-looking ones stand in front.
        return trees.sortedBy { it.height }
    }

    /** A few big trees at the very edges of the foreground, framing the view. */
    private fun edgeTrees(tops: IntArray): List<Planted> {
        val colours = if (winter) spruceColours() else oakColours()
        return listOf(4 to 38, 15 to 28, width - 9 to 34).mapIndexed { i, (x, tall) ->
            val fromRight = litFromRight
            if (winter) {
                val spruce = Spruce(tall, colours, fromRight, snowy = true, seed = 200 + i, slim = 0.36f)
                Planted(x, tops[x], tall, spruce.reach) { c, px, py -> spruce.paint(c, px, py) }
            } else {
                val oak = Broadleaf(tall - 6, colours, fromRight, 200 + i)
                Planted(x, tops[x], tall - 6, oak.reach) { c, px, py -> oak.paint(c, px, py) }
            }
        }
    }

    /** How high the sun or the moon stands, 0 on the horizon to 1 at its highest. */
    private val elevation = ((Light.HORIZON - 0.05f - light.bodyY) / 0.44f).coerceIn(0f, 1f)

    /**
     * The shadow of something [tall] standing on [x0]..[x1]: dark right under it, stretching away from the sun or the
     * moon along the surface, longer the lower the light stands, and dissolving in a dither at its far end.
     */
    private fun castShadow(tops: IntArray, x0: Int, x1: Int, tall: Int) {
        val away = if (bodyX > (x0 + x1) / 2) -1 else 1
        val length = (tall * (1.6f - elevation * 1.3f)).roundToInt().coerceAtLeast(2)
        val strength = if (light.moon) 0.22f * (0.4f + light.night) else 0.24f + light.day * 0.2f
        // On snow a shadow is blue with the sky it reflects, on grass a deeper green.
        val shadow = if (winter) tone(rgb(60, 40, 96), rgb(110, 130, 190), rgb(10, 12, 34)) else tone(rgb(20, 14, 36), rgb(30, 56, 40), rgb(6, 8, 16))
        val from = if (away < 0) x0 - length else x0
        val to = if (away < 0) x1 else x1 + length
        for (x in from..to) {
            if (x !in 0 until width) continue
            val beyond = if (away < 0) (x0 - x).coerceAtLeast(0) else (x - x1).coerceAtLeast(0)
            val fade = 1f - beyond / length.toFloat()
            for (k in 0..1) {
                val y = tops[x] + k
                if (bayer(x, y) < fade + 0.2f) blend(x, y, shadow, strength * fade * (if (k == 0) 1f else 0.6f) + (if (beyond == 0) 0.12f else 0f))
            }
        }
    }

    /**
     * A cottage on its yard: walls with beams, a pitched roof lit along its ridge, a chimney, one window and a door, a
     * band of shade under the eaves, and in winter snow on the roof in layers, icicles, drifts against the walls.
     */
    private fun house(x: Int, ground: Int, garland: Boolean) {
        val wall = tone(rgb(24, 16, 34), rgb(118, 88, 64), rgb(14, 10, 22))
        val beam = tone(rgb(34, 24, 44), rgb(84, 60, 44), rgb(20, 14, 30))
        val roof = tone(rgb(40, 22, 44), rgb(128, 62, 52), rgb(22, 14, 30))
        val w = HOUSE_W
        val h = 7
        val sunRight = litFromRight
        for (y in ground - h until ground + 1) for (dx in 0 until w) set(x + dx, y, if (dx == 0 || dx == w - 1 || y == ground - h) beam else wall)
        // The eaves shade the top of the wall, and the side turned from the light is a step darker.
        for (dx in 1 until w - 1) blend(x + dx, ground - h + 1, rgb(10, 8, 20), 0.35f)
        val shadowSide = if (sunRight) x + 1 else x + w - 2
        for (y in ground - h + 1 until ground) blend(shadowSide, y, coolShade, 0.3f)
        for (step in 0..7) for (dx in step - 1..w - step) set(x + dx, ground - h - 1 - step, roof)
        val lit = near(x + w / 2, ground - h, width * 0.4f) * max(light.glow, 0.3f)
        for (step in 0..7) {
            val edge = if (sunRight) x + w - step else x + step - 1
            blend(edge, ground - h - 1 - step, rim, 0.25f + lit * 0.6f)
        }
        for (y in ground - h - 9 until ground - h - 3) { set(x + 3, y, beam); set(x + 4, y, beam) }
        chimneys += Spot(x + 3, ground - h - 10)
        // Window and door are framed in painted trim, pale against the dark logs, which is what makes a gap in a wall
        // read at a glance as a window or a door.
        val trim = tone(rgb(150, 126, 138), rgb(236, 226, 202), rgb(74, 70, 92))
        door(x, ground, trim, sunRight)
        // The window: two by two panes in the trim, a shutter either side, a sill under it.
        val wx = x + 10
        val wy = ground - 4
        val shutter = shaded(rgb(56, 92, 70))
        val sill = trim
        for (gy in -1..2) for (gx in -1..2) set(wx + gx, wy + gy, trim)
        for (gy in -1..2) { set(wx - 2, wy + gy, shutter); set(wx + 3, wy + gy, shutter) }
        for (gx in -2..3) set(wx + gx, wy + 3, sill)
        if (light.dark) {
            for (gy in -4..5) for (gx in -4..5) {
                val d = max(abs(gx - 0.5f), abs(gy - 0.5f))
                if (d > 2.5f) blend(wx + gx, wy + gy, rgb(255, 160, 72), 0.18f / (d - 1.5f))
            }
            windows += Spot(wx, wy)
            // The window's light falls on the yard in front: a warm pool on the snow, brightest under the window.
            for (dx in -7..9) for (k in 1..3) {
                val fade = (1f - abs(dx - 1) / 9f) * (1f - (k - 1) / 3.5f)
                if (fade > 0f && bayer(wx + dx, ground + k) < fade + 0.25f) blend(wx + dx, ground + k, rgb(255, 176, 96), 0.34f * fade)
            }
            // Lit from inside: warm panes, the lower ones a shade deeper where the room is.
            for (gy in 0..1) for (gx in 0..1) set(wx + gx, wy + gy, if (gy == 0) rgb(255, 214, 128) else rgb(246, 170, 84))
        } else {
            // Glass by day holds the sky: pale above, darker below, and a glint in the corner the light comes from.
            val sky = tone(rgb(150, 110, 150), rgb(150, 190, 226), rgb(40, 50, 90))
            val deep = tone(rgb(70, 50, 90), rgb(84, 116, 160), rgb(20, 26, 54))
            for (gy in 0..1) for (gx in 0..1) set(wx + gx, wy + gy, if (gy == 0) sky else deep)
            set(if (sunRight) wx + 1 else wx, wy, mix(sky, rgb(255, 255, 255), 0.7f))
        }
        if (!winter) return
        // Snow on the roof: a fresh layer along each slope, packed under it, a crust line between.
        for (step in 0..7) {
            val left = x + step - 1
            val right = x + w - step
            set(left, ground - h - 1 - step, snow); set(right, ground - h - 1 - step, snow)
            if (step < 7) {
                set(left + 1, ground - h - 1 - step, snowy(CRUST)); set(right - 1, ground - h - 1 - step, snowy(CRUST))
                if (bayer(left + 2, step) < 0.5f) set(left + 2, ground - h - 1 - step, snowy(PACKED))
                if (bayer(right - 2, step) < 0.5f) set(right - 2, ground - h - 1 - step, snowy(PACKED))
            }
        }
        for (dx in -1..w) set(x + dx, ground - h - 2, if (dx == -1 || dx == w) snowy(PACKED) else snow)
        set(x - 2, ground - h - 1, snowy(PACKED)); set(x + w + 1, ground - h - 1, snowy(PACKED))
        val icicles = Random(x)
        // Icicles along the eave, short enough to leave the window clear, and none over the door.
        for (dx in 0 until w) {
            val long = icicles.nextInt(1, 3)
            if (icicles.nextFloat() >= 0.45f || dx in 2..5) continue
            for (dy in 0 until long) set(x + dx, ground - h + dy, tone(rgb(190, 214, 250), rgb(210, 230, 255), rgb(110, 130, 180)))
        }
        // Drifts against the walls, deeper on the side the wind comes from.
        for (dx in 0..3) for (dy in 0 until 3 - dx) set(x - 1 - dx, ground - 1 - dy, if (dy == 0) snowy(PACKED) else snow)
        for (dx in 0..1) set(x + w + dx, ground - 1, snow)
        set(x + w, ground - 2, snowy(PACKED))
        if (garland) {
            val bulbs = intArrayOf(rgb(255, 80, 80), rgb(255, 210, 90), rgb(90, 220, 130), rgb(110, 160, 255))
            for (step in 0..7) {
                set(x + step - 1, ground - h - 1 - step, bulbs[step % 4])
                set(x + w - step, ground - h - 1 - step, bulbs[(step + 2) % 4])
            }
        }
    }

    /**
     * A plank door in a frame of painted [beam] with a lintel over it, the plank turned to the light a shade paler, an
     * iron handle, and a stone step before it.
     */
    private fun door(x: Int, ground: Int, beam: Int, sunRight: Boolean) {
        // Darker and redder than the log walls, so the door reads as a door set in them.
        val plank = tone(rgb(46, 24, 30), rgb(92, 44, 30), rgb(22, 12, 18))
        val plankLit = mix(plank, rim, 0.22f)
        val seam = tone(rgb(30, 18, 26), rgb(66, 38, 26), rgb(14, 8, 14))
        for (dx in 2..5) set(x + dx, ground - 6, beam)
        for (y in ground - 5..ground) { set(x + 2, y, beam); set(x + 5, y, beam) }
        for (y in ground - 5..ground) {
            set(x + 3, y, if (sunRight) plank else plankLit)
            set(x + 4, y, if (sunRight) plankLit else plank)
        }
        // A batten across the planks, and the handle.
        set(x + 3, ground - 4, seam); set(x + 4, ground - 4, seam)
        set(x + 4, ground - 2, shaded(rgb(40, 38, 44)))
        val stone = shaded(rgb(140, 136, 142))
        for (dx in 2..5) set(x + dx, ground + 1, if (dx == 2 || dx == 5) mix(stone, rgb(0, 0, 0), 0.25f) else stone)
        // At night a thread of light under the door.
        if (light.dark) { set(x + 3, ground, rgb(255, 190, 100)); set(x + 4, ground, rgb(255, 170, 84)) }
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

        const val HOUSE_W = 15

        /** Where the campfire is wanted, as a share of the width: out between the two houses on the right. */
        const val CAMPFIRE = 0.71f

        /** Where the houses are wanted, as shares of the width, and which one keeps the New Year. */
        val HOMES = listOf(0.18f, 0.43f, 0.56f, 0.86f)
        const val FESTIVE_HOME = 0.43f

        // Snow as it looks at noon, layer by layer from the top.
        val FRESH = c(246, 249, 255)
        val CRUST = c(198, 212, 240)
        val PACKED = c(232, 238, 250)
        val ICE = c(174, 196, 234)
        val OLD = c(212, 220, 238)
        val WET = c(156, 168, 200)

        fun c(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r shl 16) or (g shl 8) or b

        val DUSK = intArrayOf(c(9, 8, 30), c(18, 14, 46), c(36, 24, 70), c(72, 36, 86), c(122, 52, 88), c(178, 74, 82))
        val WINTER_DUSK = intArrayOf(c(6, 10, 30), c(12, 20, 48), c(24, 34, 76), c(52, 54, 106), c(108, 80, 130), c(184, 112, 140))
        val DAY = intArrayOf(c(40, 88, 170), c(62, 118, 196), c(92, 148, 214), c(124, 174, 226), c(156, 196, 234), c(186, 214, 240))
        val NIGHT = intArrayOf(c(4, 6, 18), c(8, 12, 32), c(14, 20, 48), c(22, 28, 64), c(32, 36, 78), c(44, 44, 90))
    }
}

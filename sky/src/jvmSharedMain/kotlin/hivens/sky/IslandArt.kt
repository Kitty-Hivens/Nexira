package hivens.sky

import hivens.pixelart.ArtCanvas
import hivens.pixelart.Broadleaf
import hivens.pixelart.PixelGrid
import hivens.pixelart.Spruce
import hivens.pixelart.TreeColours
import hivens.pixelart.artHash
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** An ARGB picture in art pixels that the island is painted into, transparent where nothing is. */
internal class Art(val width: Int, val height: Int) : ArtCanvas {
    val px = IntArray(width * height)

    /** [c] over what is there at [alpha]. */
    fun put(x: Int, y: Int, c: Int, alpha: Float = 1f) {
        if (x !in 0 until width || y !in 0 until height) return
        val a = alpha.coerceIn(0f, 1f)
        val under = px[y * width + x]
        px[y * width + x] = if (under ushr 24 == 0) (c and 0xFFFFFF) or ((a * 255).roundToInt() shl 24) else mix(under, c or OPAQUE, a)
    }

    override fun plot(x: Int, y: Int, argb: Int) {
        if (x in 0 until width && y in 0 until height) px[y * width + x] = argb
    }

    override fun blend(x: Int, y: Int, argb: Int, alpha: Float) = put(x, y, argb, alpha)
}

private const val OPAQUE = 0xFF shl 24

private fun rgb(r: Int, g: Int, b: Int) = OPAQUE or (r.coerceIn(0, 255) shl 16) or (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)

private fun mix(x: Int, y: Int, t: Float): Int {
    fun ch(s: Int) = (((x shr s) and 0xFF) + (((y shr s) and 0xFF) - ((x shr s) and 0xFF)) * t).roundToInt()
    return OPAQUE or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
}

private fun shade(c: Int, k: Float) = rgb((((c shr 16) and 0xFF) * k).roundToInt(), (((c shr 8) and 0xFF) * k).roundToInt(), ((c and 0xFF) * k).roundToInt())

/** How an island is painted: in its season, lit from the side of the sun. */
internal class IslandLook(val winter: Boolean, val sunRight: Boolean)

/**
 * One floating island and what stands on it, painted into an [Art] of its own: a broad, lumpy body of slate rock in
 * facets lit from the sun's side, a grassy or snowy top whose moss or snow hangs over the rock, chunks jutting from the
 * underside, light thrown back up along its lower edge, crumbs falling away, and the place's landmark planted on top.
 * [top] is the row its top stands at, [cx] its middle.
 */
internal class IslandPainter(private val island: Island, slot: Int, private val hint: String?, private val look: IslandLook) {
    private val half = island.half
    // The same island looks the same in either layout: its rock follows the slot it stands in.
    private val seed = slot * 11 + 5

    /** The painting, with the island's top at [top] and its middle at [cx] within it. */
    val top: Int = 44
    val cx: Int = half + 14

    fun paint(): Art {
        val art = Art(half * 2 + 30, top + half * 2 + 44)
        art.body()
        art.landmark(hint)
        return art
    }

    private fun Art.body() {
        val r = Random(seed)
        val depth = (half * 0.72f).roundToInt().coerceAtLeast(5)
        val bottom = IntArray(half * 2 + 1)
        for (i in bottom.indices) {
            val dx = (i - half).toFloat() / half
            val profile = sqrt((1f - dx * dx).coerceAtLeast(0f)).pow(0.8f)
            val wobble = sin(i * 0.45f + seed) * 1.6f + sin(i * 0.17f + seed * 2) * 2.2f
            bottom[i] = top + 3 + ((depth * profile + wobble * profile) / 2f).roundToInt() * 2
        }
        repeat(2 + half / 10) {
            val at = r.nextInt(half / 3, half * 2 - half / 3)
            val w = r.nextInt(2, 5)
            val extra = r.nextInt(2, 6)
            for (k in at - w..at + w) if (k in bottom.indices) bottom[k] += (extra - abs(k - at)).coerceAtLeast(0)
        }
        // The rock, in facets: the nearest of a jittered grid of centres decides the facet, the light its tone.
        val cells = ArrayList<Triple<Float, Float, Float>>()
        for (gy in -1..(depth / 6 + 2)) for (gx in -1..(half * 2 / 10 + 2)) {
            cells += Triple(cx - half + gx * 10f + r.nextFloat() * 8f, top + 3 + gy * 6.5f + r.nextFloat() * 5f, r.nextFloat())
        }
        val stone = intArrayOf(rgb(134, 152, 160), rgb(106, 124, 136), rgb(82, 98, 114), rgb(62, 74, 92), rgb(46, 54, 72))
        val crack = rgb(30, 34, 48)
        val bounce = if (look.winter) rgb(150, 172, 210) else rgb(120, 150, 150)
        for (i in bottom.indices) {
            val x = cx - half + i
            for (y in top + 2..bottom[i]) {
                var best = Float.MAX_VALUE
                var second = Float.MAX_VALUE
                var cell = cells[0]
                cells.forEach { c ->
                    val d = (c.first - x) * (c.first - x) + (c.second - y) * (c.second - y) * 1.6f
                    if (d < best) { second = best; best = d; cell = c } else if (d < second) second = d
                }
                val down = (y - top).toFloat() / (depth + 6)
                val across = if (look.sunRight) 1f - i.toFloat() / bottom.size else i.toFloat() / bottom.size
                val light = 0.98f - down * 0.9f - across * 0.3f + (cell.third - 0.5f) * 0.35f
                val shadeAt = (1f - light) * stone.size + (PixelGrid.bayer(x, y) - 0.5f) * 0.6f
                var c = stone[shadeAt.toInt().coerceIn(0, stone.size - 1)]
                if (sqrt(second) - sqrt(best) < 0.7f && y > top + 5 && cell.third > 0.45f) c = crack
                if (y == bottom[i] || y == bottom[i] - 1 && artHash(x, y, seed) > 0.5f) c = stone.last()
                put(x, y, c)
            }
            // Light thrown back up off what lies below catches the underside, just inside its outline.
            put(x, bottom[i] - 1, bounce, 0.55f)
            if (artHash(x, 2, seed) > 0.4f) put(x, bottom[i] - 2, bounce, 0.3f)
        }
        if (look.winter) snowCap(bottom) else grass(r)
        // Crumbs falling away beneath it.
        repeat(4 + half / 6) {
            val i = r.nextInt(half / 3, half * 2 - half / 3)
            val y = bottom[i] + r.nextInt(3, 14)
            val c = stone[r.nextInt(2, 5)]
            put(cx - half + i, y, c)
            if (r.nextFloat() < 0.4f) { put(cx - half + i + 1, y, c); put(cx - half + i, y + 1, stone.last()) }
        }
        if (hint == SkyLandmarks.SMITHY) {
            val wx = cx + half - 5
            val end = bottom[half * 2 - 5] + 24
            for (y in top + 1 until end) {
                val fade = ((end - y) / 24f).coerceIn(0f, 1f)
                for (dx in 0..1) put(wx + dx, y, if (artHash(wx + dx, y, 9) > 0.7f) rgb(240, 248, 255) else rgb(140, 190, 240), fade)
            }
        }
        if (hint == SkyLandmarks.LIGHTHOUSE) {
            val at = cx + (half * 0.35f).roundToInt()
            if (look.winter) Spruce((half / 2 * 2.6f).roundToInt(), CONIFER, look.sunRight, snowy = true, seed = seed, slim = 0.36f).paint(this, at, top + 1)
            else Broadleaf(half + 4, BROADLEAF, look.sunRight, seed).paint(this, at, top + 1)
        }
    }

    private fun Art.grass(r: Random) {
        val grass = intArrayOf(rgb(152, 180, 90), rgb(114, 148, 66), rgb(80, 110, 52), rgb(54, 80, 44))
        val moss = rgb(68, 98, 50)
        for (i in -1..half * 2 + 1) {
            val x = cx - half + i
            val lump = if (artHash(i / 3, 0, seed) > 0.55f) 2 else if (artHash(i / 2, 1, seed) > 0.5f) 1 else 0
            val y0 = top - lump
            for (k in 0..(4 + lump)) put(x, y0 + k, grass[(k * 4 / (5 + lump)).coerceAtMost(3)])
            if (artHash(x, y0, seed + 7) > 0.85f) put(x, y0 - 1, grass[0])
            if (artHash(x, y0, seed + 8) > 0.97f) put(x, y0 - 1, if (artHash(x, 1, seed) > 0.5f) rgb(236, 214, 96) else rgb(220, 120, 140))
            val edge = abs(i - half).toFloat() / half
            val drip = when {
                edge > 0.8f && artHash(i, 3, seed) > 0.35f -> r.nextInt(1, 5)
                artHash(i / 2, 4, seed) > 0.8f -> r.nextInt(1, 3)
                else -> 0
            }
            for (d in 0 until drip) put(x, top + 5 + d, if (d == drip - 1) shade(moss, 0.8f) else moss)
        }
    }

    /** The snow on the island in the layers it fell in, fresh on top to wet at the bottom, drooping over the shoulders. */
    private fun Art.snowCap(bottom: IntArray) {
        val fresh = rgb(250, 252, 255)
        val lit = rgb(232, 239, 251)
        val crust = rgb(190, 206, 236)
        val packed = rgb(226, 234, 250)
        val ice = rgb(168, 192, 232)
        val old = rgb(204, 214, 238)
        val wet = rgb(150, 166, 204)
        val span = half + 2
        val toLight = if (look.sunRight) 1 else -1
        for (i in -span..span) {
            val x = cx + i
            val edge = abs(i).toFloat() / span
            val drift = sin(i * 0.31f + seed) * 1.2f + sin(i * 0.11f + seed * 3) * 1.6f
            val depthHere = ((7f + drift) * sqrt((1f - edge * edge).coerceAtLeast(0f))).roundToInt().coerceAtLeast(if (edge < 0.97f) 1 else 0)
            val rise = ((1f - edge * edge) * 1.5f + drift * 0.6f).roundToInt().coerceAtLeast(0)
            val droop = if (edge > 0.82f) ((edge - 0.82f) * 22f).roundToInt() else 0
            val y0 = top - rise + droop
            val rows = depthHere + 2
            fun wander(k: Int) = (sin(i * 0.27f + seed + k * 2.1f) * 0.9f).roundToInt()
            val crustAt = (2 + wander(0)).coerceIn(1, rows - 1)
            val iceAt = (crustAt + 2 + (rows - 4) / 2 + wander(1)).coerceIn(crustAt + 1, rows)
            val wetFrom = rows - 1 - (if (artHash(x, 3, seed) > 0.6f) 1 else 0)
            for (k in 0 until rows) {
                val y = y0 + k
                val c = when {
                    k == 0 -> if (artHash(x, y, seed + 1) > 0.93f) rgb(255, 255, 255) else fresh
                    k < crustAt -> if (i * toLight > 0) fresh else lit
                    k == crustAt -> crust
                    k < iceAt -> packed
                    k == iceAt -> if (artHash(x, y, seed + 2) > 0.85f) rgb(236, 246, 255) else ice
                    k < wetFrom -> old
                    else -> wet
                }
                put(x, y, c)
            }
            val base = y0 + rows
            val drip = (artHash(x, 4, seed) * 3f).toInt()
            for (d in 0 until drip) put(x, base + d, if (d == drip - 1) rgb(120, 136, 170) else wet, 0.8f - d * 0.2f)
            if (artHash(x, 5, seed) > 0.86f) put(x, base, rgb(70, 98, 60))
            if (edge > 0.7f && artHash(i, 7, seed) > 0.55f) {
                val len = (2 + artHash(i, 8, seed) * 6).roundToInt()
                for (d in 0 until len) {
                    val inward = if (i < 0) d / 3 else -(d / 3)
                    put(x + inward, base + d, if (d == len - 1) old else lit)
                    if (d == len - 1 && artHash(i, 9, seed) > 0.5f) put(x + inward, base + d + 1, wet)
                }
            }
            if (edge > 0.6f && artHash(i, 11, seed) > 0.75f) {
                val len = (1 + artHash(i, 12, seed) * 4).roundToInt()
                for (d in 0 until len) put(x, base + 2 + d, rgb(196, 222, 255), 1f - d * 0.2f)
            }
        }
        // Bits of snow on the lit upper facets of the rock.
        for (i in bottom.indices) {
            val x = cx - half + i
            for (y in top + 6 until top + 10) if (artHash(x, y, seed + 13) > 0.92f && i < bottom.size * 0.6f) put(x, y, lit, 0.8f)
        }
    }

    /** What stands on the island for its place's [hint], sized against its top and planted in it: a cairn where the sky has no such landmark. */
    private fun Art.landmark(hint: String?) {
        val ground = top
        val wood = rgb(132, 94, 62)
        val woodDark = rgb(96, 66, 44)
        val roof = rgb(160, 70, 58)
        val snow = rgb(242, 246, 255)
        val winter = look.winter
        fun cottage(x: Int, w: Int, h: Int, roofColour: Int, lit: Boolean) {
            for (y in ground - h until ground) for (dx in 0 until w) put(x + dx, y, if (dx == 0 || dx == w - 1) woodDark else if ((y + dx) % 4 == 0) shade(wood, 0.92f) else wood)
            val peak = (w + 1) / 2
            for (s in 0..peak) for (dx in s - 1..w - s) put(x + dx, ground - h - 1 - s, if (winter && s >= peak - 1) snow else if (dx == s - 1) shade(roofColour, 1.15f) else roofColour)
            if (winter) for (dx in -1..w) put(x + dx, ground - h - 1, snow)
            for (k in 1..3) put(x + w - 3, ground - k, rgb(40, 30, 24))
            val glass = if (lit) rgb(255, 206, 120) else rgb(150, 190, 226)
            put(x + 1, ground - h + 2, glass); put(x + 2, ground - h + 2, glass); put(x + 1, ground - h + 3, glass); put(x + 2, ground - h + 3, glass)
        }
        val cx = cx
        when (hint) {
            SkyLandmarks.COTTAGES -> {
                cottage(cx - 11, 8, 5, roof, false)
                cottage(cx + 2, 9, 6, rgb(70, 110, 160), false)
                for (i in 0..3) put(cx - 1 + i, ground - 1, rgb(170, 150, 120))
            }
            SkyLandmarks.MARKET -> {
                for (y in ground - 6 until ground) { put(cx - 6, y, woodDark); put(cx + 6, y, woodDark) }
                for (x in cx - 6..cx + 6) { put(x, ground - 2, wood); put(x, ground - 3, shade(wood, 1.1f)) }
                for (x in cx - 7..cx + 7) {
                    val stripe = ((x - cx + 7) / 2) % 2 == 0
                    put(x, ground - 7, if (stripe) rgb(224, 72, 64) else rgb(246, 238, 226))
                    if ((x - cx) % 2 == 0) put(x, ground - 6, if (stripe) rgb(224, 72, 64) else rgb(246, 238, 226))
                }
                if (winter) for (x in cx - 7..cx + 7) put(x, ground - 8, snow, 0.9f)
                put(cx - 4, ground - 4, rgb(250, 200, 80)); put(cx - 3, ground - 4, rgb(120, 200, 110))
                put(cx + 2, ground - 4, rgb(200, 90, 90)); put(cx + 3, ground - 4, rgb(140, 120, 220))
                cottage(cx + 9, 4, 3, woodDark, false)
            }
            SkyLandmarks.NOTICEBOARD -> {
                for (y in ground - 6 until ground) { put(cx - 3, y, woodDark); put(cx + 3, y, woodDark) }
                for (y in ground - 9 until ground - 4) for (x in cx - 4..cx + 4) put(x, y, if (y == ground - 9 || y == ground - 5 || x == cx - 4 || x == cx + 4) woodDark else rgb(150, 112, 74))
                for (x in cx - 5..cx + 5) put(x, ground - 10, if (winter) snow else roof)
                put(cx - 2, ground - 8, rgb(242, 234, 212)); put(cx - 2, ground - 7, rgb(242, 234, 212)); put(cx - 1, ground - 8, rgb(242, 234, 212))
                put(cx + 1, ground - 7, rgb(242, 234, 212)); put(cx + 2, ground - 7, rgb(242, 234, 212)); put(cx + 2, ground - 6, rgb(220, 200, 180))
            }
            SkyLandmarks.FLAG_HOUSE -> {
                cottage(cx - 6, 10, 6, rgb(66, 104, 160), true)
                for (y in ground - 15 until ground) put(cx + 7, y, rgb(196, 196, 206))
                for (dy in 0..2) for (dx in 1..4) put(cx + 7 + dx, ground - 15 + dy + (if (dx > 2 && dy == 0) 1 else 0), rgb(255, 196, 107))
            }
            SkyLandmarks.MANNEQUIN -> {
                for (y in ground - 9 until ground) put(cx - 3, y, woodDark)
                for (dx in -2..2) put(cx - 3 + dx, ground - 7, woodDark)
                for (y in ground - 8 until ground - 4) for (dx in -2..2) put(cx - 3 + dx, y, rgb(170, 178, 196))
                for (dx in -1..1) for (dy in 0..1) put(cx - 3 + dx, ground - 11 + dy, rgb(184, 190, 206))
                put(cx - 3, ground - 10, rgb(40, 40, 50))
                for (y in ground - 4 until ground) for (dx in 0..5) put(cx + 2 + dx, y, if (y == ground - 4 || dx == 0 || dx == 5) woodDark else wood)
                put(cx + 4, ground - 3, rgb(230, 200, 90)); put(cx + 5, ground - 3, rgb(230, 200, 90))
            }
            SkyLandmarks.SMITHY -> {
                cottage(cx - 8, 9, 5, rgb(90, 90, 100), false)
                for (y in ground - 13 until ground - 6) { put(cx - 1, y, rgb(84, 80, 90)); put(cx, y, rgb(84, 80, 90)) }
                put(cx - 1, ground - 3, rgb(255, 150, 60)); put(cx - 2, ground - 3, rgb(255, 200, 90))
                for (dx in 0..5) put(cx + 3 + dx, ground - 3, rgb(70, 70, 80))
                for (dx in 1..4) put(cx + 3 + dx, ground - 2, rgb(56, 56, 66))
                put(cx + 5, ground - 1, rgb(56, 56, 66)); put(cx + 6, ground - 1, rgb(56, 56, 66))
                put(cx + 3, ground - 4, rgb(150, 150, 160))
            }
            SkyLandmarks.TERMINAL -> {
                for (y in ground - 9 until ground) for (dx in 0..4) put(cx - 2 + dx, y, if (dx == 0 || dx == 4 || y == ground - 9) rgb(70, 72, 86) else rgb(96, 98, 112))
                val green = rgb(120, 240, 170)
                put(cx - 1, ground - 7, green); put(cx, ground - 6, green); put(cx - 1, ground - 5, green)
                put(cx + 1, ground - 4, green); put(cx + 2, ground - 4, green)
                for (dy in -3..3) for (dx in -4..6) if (PixelGrid.bayer(cx + dx, ground - 6 + dy) < 0.18f) put(cx + dx, ground - 6 + dy, green, 0.25f)
            }
            SkyLandmarks.LIGHTHOUSE -> {
                for (y in ground - 16 until ground) for (dx in -2..1) put(cx + dx, y, if (((ground - y) / 4) % 2 == 1) rgb(206, 70, 60) else rgb(240, 236, 230))
                for (dx in -3..2) put(cx + dx, ground - 16, rgb(60, 60, 70))
                for (dx in -2..1) { put(cx + dx, ground - 17, rgb(255, 222, 130)); put(cx + dx, ground - 18, rgb(255, 236, 170)) }
                for (dx in -3..2) put(cx + dx, ground - 19, rgb(60, 60, 70))
                for (dx in -1..0) put(cx + dx, ground - 20, if (winter) snow else rgb(60, 60, 70))
                for (i in 1..10) put(cx + 2 + i, ground - 18 + (i / 4), rgb(255, 236, 170), 0.35f - i * 0.03f)
            }
            else -> {
                // A cairn of a few stones, the top one capped with snow in winter.
                val stone = rgb(140, 140, 150)
                val stoneDark = rgb(96, 96, 108)
                for (dx in -3..3) put(cx + dx, ground - 1, if (dx < 0) stone else stoneDark)
                for (dx in -2..2) put(cx + dx, ground - 2, if (dx < 0) stone else stoneDark)
                for (dx in -1..1) put(cx + dx, ground - 3, if (dx < 0) stone else stoneDark)
                put(cx, ground - 4, if (winter) snow else stone)
            }
        }
    }

    private companion object {
        val CONIFER = TreeColours(
            leaves = intArrayOf(rgb(18, 40, 44), rgb(28, 64, 58), rgb(40, 90, 70), rgb(58, 120, 84), rgb(104, 158, 110)),
            snow = intArrayOf(rgb(248, 251, 255), rgb(222, 230, 246), rgb(184, 198, 230)),
            bark = intArrayOf(rgb(110, 78, 56), rgb(66, 46, 38)),
        )
        val BROADLEAF = TreeColours(
            leaves = intArrayOf(rgb(24, 46, 34), rgb(36, 72, 44), rgb(52, 98, 54), rgb(76, 130, 66), rgb(126, 170, 88)),
            snow = intArrayOf(rgb(248, 251, 255), rgb(222, 230, 246), rgb(184, 198, 230)),
            bark = intArrayOf(rgb(104, 78, 58), rgb(60, 44, 36)),
        )
    }
}

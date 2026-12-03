package dev.hivens.pixelart

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** Where a painter puts its pixels, in ARGB: one of the village's layers, or an image in a test. */
interface ArtCanvas {
    fun plot(x: Int, y: Int, argb: Int)
    fun blend(x: Int, y: Int, argb: Int, alpha: Float)
}

/** A stable noise in 0..1 for a pixel, so the same tree comes out the same every time it is painted. */
fun artHash(x: Int, y: Int, seed: Int = 0): Float {
    var h = x * 374761393 + y * 668265263 + seed * 1442695041
    h = (h xor (h ushr 13)) * 1274126177
    return ((h xor (h ushr 16)) and 0xFFFF) / 65535f
}

/**
 * The colours a tree is painted in. [leaves] runs from the outline to the lightest tip, five of them, needles or
 * leaves. [snow] is lit, middle and shaded. [bark] is lit and dark.
 */
class TreeColours(val leaves: IntArray, val snow: IntArray, val bark: IntArray)

/** What dresses the spruce kept for the New Year: baubles in [baubles], a garland of [garland], a [star], glowing when [lit]. */
class Dressing(val baubles: IntArray, val garland: Int, val star: Int, val lit: Boolean)

/** A tree drawn first into its own small grid, then put on the canvas, so outlines and snow can look at neighbours. */
private class Grid(val width: Int, val height: Int) {
    val tone = IntArray(width * height) { EMPTY }
    val tier = IntArray(width * height) { -1 }
    val share = FloatArray(width * height)
    val paint = IntArray(width * height)

    fun inside(c: Int, r: Int) = c in 0 until width && r in 0 until height
    fun at(c: Int, r: Int): Int = if (inside(c, r)) tone[r * width + c] else EMPTY
    fun tierAt(c: Int, r: Int): Int = if (inside(c, r)) tier[r * width + c] else -1
    fun filled(c: Int, r: Int) = at(c, r) >= 0

    fun put(canvas: ArtCanvas, left: Int, top: Int) {
        for (r in 0 until height) for (c in 0 until width) {
            val p = paint[r * width + c]
            if (p != 0) canvas.plot(left + c, top + r, p)
        }
    }

    companion object {
        const val EMPTY = -1
        const val GAP = -2
    }
}

/**
 * A spruce the way pixel artists draw one: tiers of branches widening downwards, each tier's edge ragged, with tips
 * that stick out and droop at its hem, needles in short horizontal strokes of four greens, lit from the side of
 * [lightFromRight], a dark band under each tier where it shades the one below, the sky showing through here and there
 * on the bigger ones, snow lying on every shelf when [snowy]. [height] counts from the ground to the tip, and [slim]
 * sets the widest tier's half width as a share of it.
 */
class Spruce(
    private val height: Int,
    private val colours: TreeColours,
    private val lightFromRight: Boolean,
    private val snowy: Boolean,
    private val seed: Int,
    slim: Float = 0.38f,
    private val dressing: Dressing? = null,
) {
    private val maxHalf = max(2, (height * slim).roundToInt())

    /** Half the width of the lowest tier, the tree's footprint either side of its trunk. */
    val reach: Int get() = maxHalf

    fun paint(canvas: ArtCanvas, x: Int, ground: Int) {
        val pad = 4
        val cx = maxHalf + 5
        val grid = Grid(cx * 2 + 1, pad + height + 2)
        val lit = if (lightFromRight) 1 else -1
        val trunkShown = max(1, height / 9)
        val crown = height - trunkShown
        val ragged = height >= RAGGED
        val tiers = (crown / 7).coerceIn(if (ragged) 2 else 3, 6)
        val bottoms = IntArray(tiers) { i -> pad + (crown * ((i + 1f) / tiers).pow(1.12f)).roundToInt() }
        val wides = FloatArray(tiers) { i -> maxHalf * (0.3f + 0.7f * (i + 1f) / tiers) }

        // The tiers, lowest first, so each one above lays its hem over the narrow top of the one below.
        for (i in tiers - 1 downTo 0) {
            // Each tier starts hidden under the hem of the one above, narrower than that hem, and flares out below it.
            val top = if (i == 0) pad else bottoms[i - 1] - ((bottoms[i] - bottoms[i - 1]) * 0.4f).roundToInt()
            val bottom = bottoms[i]
            val wide = wides[i]
            // A big tree's tier starts well inside the hem above it. A small one's starts nearly as wide, a stepped cone,
            // since a deep notch on so few pixels reads as a waist with arms out above it.
            val narrow = if (i == 0) 0f else wides[i - 1] * (if (ragged) 0.5f else 0.85f)
            for (r in top until bottom) {
                val t = (r - top).toFloat() / max(1, bottom - 1 - top)
                val half = narrow + (wide - narrow) * t.pow(0.85f)
                for (side in intArrayOf(-1, 1)) {
                    var edge = half.roundToInt()
                    // A big tree's edge is ragged row by row. On a small one a pixel either way is too much of its
                    // width and the tree reads lumpy and lopsided, so it keeps a clean cone flaring at the hem.
                    if (ragged) {
                        if (t > 0.3f) edge += (artHash(r, side, seed) * 3f).toInt().coerceAtMost(2) - 1
                        if (t > 0.68f && artHash(r, side + 5, seed) > 0.5f) edge += 1 + (artHash(r, side + 9, seed) * 2f).toInt().coerceAtMost(1)
                    }
                    for (d in (if (side == 1) 1 else 0)..edge) {
                        val c = cx + d * side
                        if (!grid.inside(c, r)) continue
                        val u = d * side / max(1f, half)
                        val k = r * grid.width + c
                        // Now and then the sky shows through, low in a tier and away from the trunk.
                        if (height >= 18 && abs(u) in 0.4f..0.85f && t in 0.45f..0.92f && artHash(c, r, seed + 3) > 0.93f) {
                            grid.tone[k] = if (grid.tone[k] >= 0) 0 else Grid.GAP
                            grid.tier[k] = i
                            continue
                        }
                        var v = 0.58f + 0.26f * u * lit + 0.2f * (1f - t) - 0.3f * t * t - 0.12f * (1f - abs(u))
                        v += (artHash((c + r % 3) / 3, r, seed) - 0.5f) * 0.4f
                        grid.tone[k] = (v * 3.6f).roundToInt().coerceIn(1, 4)
                        grid.tier[k] = i
                        grid.share[k] = t
                    }
                    // The outermost tip of a big tree's hem droops by a row. On a small one it would hang like a hand.
                    val tip = cx + edge * side
                    if (ragged && t > 0.85f && grid.inside(tip, r + 1) && grid.at(tip, r + 1) == Grid.EMPTY) {
                        grid.tone[(r + 1) * grid.width + tip] = 1
                        grid.tier[(r + 1) * grid.width + tip] = i
                        grid.share[(r + 1) * grid.width + tip] = 1f
                    }
                }
            }
        }

        // Shading that depends on neighbours: under each hem, along the outline, on the lit tops.
        val shaded = grid.tone.copyOf()
        for (r in 0 until grid.height) for (c in 0 until grid.width) {
            val k = r * grid.width + c
            var v = grid.tone[k]
            if (v < 0) continue
            val own = grid.tier[k]
            val above = grid.tierAt(c, r - 1)
            val side = (c - cx) * lit
            // Just under a hem the tier below lies in its shade, deepest near the trunk.
            if (above in 0 until own && abs(c - cx) < wides[own] * 0.75f) v -= if (abs(c - cx) < wides[own] * 0.35f) 2 else 1
            if (!grid.filled(c, r + 1)) v = if (side > 0) min(v, 2) else 0
            if (!grid.filled(c - lit, r)) v = 0
            if (grid.at(c, r - 1) == Grid.EMPTY && side >= 0 && v > 0) v = 4
            shaded[k] = v.coerceIn(0, 4)
        }
        for (k in shaded.indices) if (shaded[k] >= 0) grid.paint[k] = colours.leaves[shaded[k]]

        // Snow lies on whatever faces up: the slope of each tier and the tip, thinner on the side turned from the light,
        // and in strokes across each tier's upper slope, the cone's surface seen from a little above.
        if (snowy) {
            for (r in 0 until grid.height) for (c in 0 until grid.width) {
                val k = r * grid.width + c
                if (grid.tone[k] < 0 || grid.at(c, r - 1) != Grid.EMPTY) continue
                val side = (c - cx) * lit
                if (r != pad && side < -1 && artHash(c, r, seed + 11) < 0.5f) continue
                grid.paint[k] = colours.snow[if (side > 1) 0 else if (side >= -1) 1 else 2]
                if (grid.filled(c, r + 1) && abs(c - cx) > 1 && artHash(c, r, seed + 12) > 0.6f) grid.paint[k + grid.width] = colours.snow[2]
            }
            if (height >= 16) for (i in 1 until tiers) for (sideSign in intArrayOf(-1, 1)) {
                val first = bottoms[i - 1]
                val strokes = if (sideSign == lit) 3 else 2
                for (d in 0 until strokes) {
                    val r = first + d
                    var outer = -1
                    for (o in 0 until cx) {
                        val c = cx + o * sideSign
                        if (grid.tierAt(c, r) == i && grid.at(c, r) >= 0) outer = o
                    }
                    val inset = 2 + (artHash(i, sideSign, seed + 13) * 2f).toInt()
                    if (outer - inset < 2) continue
                    val c = cx + (outer - inset) * sideSign
                    // A gap where the sky shows through stays open.
                    if (grid.at(c, r) < 0) continue
                    grid.paint[r * grid.width + c] = colours.snow[if (sideSign == lit) 0 else 2]
                    if (sideSign == lit && d == 0 && grid.filled(c - sideSign, r)) grid.paint[r * grid.width + c - sideSign] = colours.snow[1]
                }
            }
        }

        // The trunk, behind the crown, showing below the lowest hem.
        val trunkWidth = if (height >= 30) 3 else if (height >= 12) 2 else 1
        val groundRow = pad + height
        for (r in bottoms.last() - 3 until groundRow) for (w in 0 until trunkWidth) {
            val c = cx - trunkWidth / 2 + w
            if (grid.at(c, r) != Grid.EMPTY && grid.at(c, r) != Grid.GAP) continue
            val litSide = if (lightFromRight) w == trunkWidth - 1 else w == 0
            grid.paint[r * grid.width + c] = if (litSide && trunkWidth > 1) colours.bark[0] else colours.bark[1]
        }

        // Snow heaped round the foot.
        if (snowy && height >= 10) {
            val mound = max(2, (wides.last() * 0.4f).roundToInt())
            for (d in -mound..mound) {
                val side = d * lit
                grid.paint[(groundRow - 1) * grid.width + cx + d] = colours.snow[if (side > mound / 3) 0 else if (side > -mound / 3) 1 else 2]
            }
            if (mound >= 4) for (d in -(mound - 2)..(mound - 2)) grid.paint[(groundRow - 2) * grid.width + cx + d] = colours.snow[if (d * lit > 0) 0 else 1]
        }

        dressing?.let { dress(grid, it, cx, pad) }
        grid.put(canvas, x - cx, ground - height - pad)
        dressing?.let { if (it.lit) glow(grid, it, cx, pad, canvas, x - cx, ground - height - pad) }
    }

    /** Baubles with a glint, a garland across each tier with bulbs along it, and a star on the tip. */
    private fun dress(grid: Grid, dressing: Dressing, cx: Int, pad: Int) {
        val big = height >= 26
        val wanted = max(3, height / 4)
        val taken = ArrayList<Pair<Int, Int>>()
        val candidates = ArrayList<Triple<Int, Int, Float>>()
        for (r in pad + 3 until grid.height - 3) for (c in 0 until grid.width) {
            val k = r * grid.width + c
            if (grid.tone[k] < 0 || grid.share[k] !in 0.25f..0.9f) continue
            if (!grid.filled(c - 1, r) || !grid.filled(c + 2, r) || !grid.filled(c, r + 2)) continue
            candidates += Triple(c, r, artHash(c, r, seed + 50))
        }
        candidates.sortByDescending { it.third }
        for ((c, r, _) in candidates) {
            if (taken.size >= wanted) break
            if (taken.any { (tc, tr) -> abs(tc - c) + abs(tr - r) < (if (big) 6 else 4) }) continue
            taken += c to r
        }
        taken.forEachIndexed { i, (c, r) ->
            val colour = dressing.baubles[i % dressing.baubles.size]
            if (big) {
                for (dr in 0..1) for (dc in 0..1) grid.paint[(r + dr) * grid.width + c + dc] = colour
                grid.paint[r * grid.width + c] = WHITE
            } else {
                grid.paint[r * grid.width + c] = colour
            }
        }
        // A garland across each tier but the top one, sloping one way and then the other, a bulb every third pixel.
        val rows = (0 until grid.height).filter { r -> (0 until grid.width).any { grid.tone[r * grid.width + it] >= 0 } }
        if (rows.isEmpty()) return
        val first = rows.first()
        val span = rows.last() - first
        var bulb = 0
        for (n in 1..3) {
            val mid = first + span * (n * 0.25f + 0.05f)
            val slope = if (n % 2 == 0) 0.3f else -0.3f
            for (c in 0 until grid.width) {
                val r = (mid + (c - cx) * slope).roundToInt()
                if (!grid.inside(c, r) || grid.tone[r * grid.width + c] < 0) continue
                if (!grid.filled(c, r - 1) || !grid.filled(c, r + 1)) continue
                grid.paint[r * grid.width + c] = if (c % 3 == 0) dressing.baubles[(bulb++) % dressing.baubles.size] else dressing.garland
            }
        }
        // The star: a cross with a white heart, standing on the tip.
        val arm = if (height >= 20) 2 else 1
        val sr = pad - arm - 1
        for (d in -arm..arm) {
            if (grid.inside(cx + d, sr)) grid.paint[sr * grid.width + cx + d] = dressing.star
            if (grid.inside(cx, sr + d)) grid.paint[(sr + d) * grid.width + cx] = dressing.star
        }
        grid.paint[sr * grid.width + cx] = WHITE
    }

    /** At night the star and the bulbs throw a dithered glow round themselves. */
    private fun glow(grid: Grid, dressing: Dressing, cx: Int, pad: Int, canvas: ArtCanvas, left: Int, top: Int) {
        val arm = if (height >= 20) 2 else 1
        val sx = left + cx
        val sy = top + pad - arm - 1
        for (dy in -6..6) for (dx in -6..6) {
            val d = sqrt((dx * dx + dy * dy).toFloat())
            if (d < arm + 1f || d > 6f) continue
            val a = 0.4f * (1f - d / 6f)
            if (artHash(sx + dx, sy + dy, 71) < a * 2f) canvas.blend(sx + dx, sy + dy, dressing.star, a)
        }
        for (r in 0 until grid.height) for (c in 0 until grid.width) {
            val p = grid.paint[r * grid.width + c]
            if (p == dressing.garland || p == WHITE || p == 0 || dressing.baubles.none { it == p }) continue
            for ((dc, dr) in NEIGHBOURS) if (!grid.filled(c + dc, r + dr) || grid.paint[(r + dr) * grid.width + c + dc] != p) canvas.blend(left + c + dc, top + r + dr, p, 0.3f)
        }
    }

    private companion object {
        /** From this height up a spruce's tiers are ragged. */
        const val RAGGED = 18
        const val WHITE = (0xFF shl 24) or 0xFFFFFF
        val NEIGHBOURS = listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)
    }
}

/**
 * A broadleaf tree: a trunk that forks into its crown and a crown of round clumps, each clump dark beneath, lit on the
 * side of [lightFromRight] and topped with a light cap, its rim broken by single leaves so it reads soft.
 */
class Broadleaf(
    private val height: Int,
    private val colours: TreeColours,
    private val lightFromRight: Boolean,
    private val seed: Int,
) {
    private val crownHalf = max(3, (height * 0.42f).roundToInt())

    val reach: Int get() = crownHalf

    fun paint(canvas: ArtCanvas, x: Int, ground: Int) {
        // Room for the clumps out at the crown's edge, which reach past its half width on a tall tree, so none is cut off
        // straight by the edge of the grid.
        val pad = 3 + height / 8
        val cx = crownHalf + 5 + height / 6
        val grid = Grid(cx * 2 + 1, pad + height + 2)
        val lit = if (lightFromRight) 1 else -1
        val groundRow = pad + height
        val crownMid = pad + (height * 0.36f).roundToInt()
        // Trunk and fork, then the crown over them.
        val trunkTop = pad + (height * 0.5f).roundToInt()
        for (r in trunkTop until groundRow) for (w in 0..1) grid.paint[r * grid.width + cx - 1 + w] = colours.bark[if ((w == 1) == lightFromRight) 0 else 1]
        grid.paint[(groundRow - 1) * grid.width + cx - 2] = colours.bark[1]
        grid.paint[(groundRow - 1) * grid.width + cx + 1] = colours.bark[1]
        for (s in 1..(height / 5)) {
            grid.paint[(trunkTop - s) * grid.width + cx - 1 - s / 2] = colours.bark[1]
            grid.paint[(trunkTop - s) * grid.width + cx + s / 2] = colours.bark[0]
        }
        class Clump(val c: Float, val r: Float, val radius: Float)
        val count = 5 + height / 6
        val clumps = List(count) { i ->
            val a = i.toFloat() / count * 6.28f + artHash(i, 0, seed) * 0.8f
            val spread = 0.55f + artHash(i, 1, seed) * 0.4f
            Clump(
                cx + cos(a) * crownHalf * 0.62f * spread,
                crownMid + sin(a) * height * 0.2f * spread,
                height * (0.17f + artHash(i, 2, seed) * 0.1f),
            )
        } + Clump(cx.toFloat(), crownMid - height * 0.12f, height * 0.26f)
        clumps.sortedBy { it.r }.forEachIndexed { i, clump ->
            val reach = clump.radius.toInt() + 2
            for (dr in -reach..reach) for (dc in -reach..reach) {
                val d = sqrt((dc * dc + dr * dr).toFloat())
                // The rim is broken: a leaf out past it here, a bite out of it there.
                val rim = clump.radius + (if (artHash(dc + clump.c.toInt(), dr + clump.r.toInt(), seed + 4) > 0.78f) 1f else 0f) -
                    (if (artHash(dc + clump.c.toInt(), dr + clump.r.toInt(), seed + 5) > 0.85f) 1f else 0f)
                if (d > rim) continue
                val c = (clump.c + dc).roundToInt()
                val r = (clump.r + dr).roundToInt()
                if (!grid.inside(c, r)) continue
                val lift = (-dr + dc * lit * 0.7f) / clump.radius
                var v = 1.6f + lift * 1.5f + (artHash((c + r % 2) / 2, r, seed) - 0.5f) * 0.9f
                if (d > clump.radius - 1f && lift < 0f) v -= 1f
                grid.tone[r * grid.width + c] = v.roundToInt().coerceIn(1, 4)
                grid.tier[r * grid.width + c] = i
            }
        }
        for (r in 0 until grid.height) for (c in 0 until grid.width) {
            val k = r * grid.width + c
            var v = grid.tone[k]
            if (v < 0) continue
            if (!grid.filled(c, r + 1) || !grid.filled(c - lit, r)) v = 0
            val above = grid.tierAt(c, r - 1)
            if (above > grid.tier[k] && grid.tone[k] > 1) v -= 1
            grid.paint[k] = colours.leaves[v.coerceIn(0, 4)]
        }
        grid.put(canvas, x - cx, ground - height - pad)
    }
}

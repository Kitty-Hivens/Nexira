package hivens.village

import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Snow as a small simulation, stepped at a fixed rate whatever the frame rate. Flakes fall in three depths with
 * weight, drag and a wind that gusts, and the pointer pushes the air round it. A flake that reaches the middle or the near
 * hills lands and adds to the snow lying there. The far ones fall behind the far hills. Lying snow piles up column by
 * column, slides down where a drift grows steeper than snow can hold, settles slowly, and can be taken away again: blown
 * off a crest, trodden down, swept up by the pointer.
 *
 * Works in art pixels on the ground's tops as painted, [width] and [height] being the art's. Nothing here draws.
 */
internal class SnowSim(
    private val width: Int,
    private val height: Int,
    private val tops: Array<IntArray>,
    flakeCount: Int,
    shelter: List<IntRange> = emptyList(),
    private val random: Random = Random(5),
) {
    /** Columns of the middle layer kept clear to a thin layer, the way people clear the snow along their walls. */
    private val cleared = BooleanArray(width).also { mask -> shelter.forEach { span -> for (x in span) if (x in 0 until width) mask[x] = true } }

    class Flake(var x: Float, var y: Float, var vx: Float, var vy: Float, val depth: Int, val weight: Float, val sway: Float)

    /** A grain of lying snow lifted into the air: by the wind off a crest, or by the pointer. */
    class Grain(var x: Float, var y: Float, var vx: Float, var vy: Float, var age: Float, val life: Float, val depth: Int)

    val flakes: List<Flake> = List(flakeCount) {
        val roll = random.nextFloat()
        val depth = if (roll < 0.5f) Depth.FAR else if (roll < 0.88f) Depth.MID else Depth.NEAR
        Flake(random.nextFloat() * width, random.nextFloat() * height, 0f, 0f, depth, 0.7f + random.nextFloat() * 0.6f, random.nextFloat() * 6.28f)
    }

    /** How deep the fallen snow lies on each column of each layer, in art pixels. The far layer keeps none. */
    val pack: Array<FloatArray> = Array(3) { FloatArray(width) }

    val grains = ArrayList<Grain>()

    /** The wind across the scene, in art pixels a second, positive to the right. */
    var wind = 0f
        private set

    private var clock = 0f
    private var owed = 0f
    private var pointer: Pointer? = null

    /** Where the pointer is over the art and how fast it moves, in art pixels and art pixels a second. */
    class Pointer(val x: Float, val y: Float, val vx: Float, val vy: Float)

    /** The top of what lies on [depth]'s ground at [x]: the ground's top less the snow on it. */
    fun surface(depth: Int, x: Int): Float {
        val i = x.coerceIn(0, width - 1)
        return tops[depth][i] - pack[depth][i]
    }

    /** Takes up to [amount] of lying snow off [depth] at [x], returning how much there was to take. */
    fun take(depth: Int, x: Int, amount: Float): Float {
        if (x !in 0 until width) return 0f
        val taken = min(amount, pack[depth][x])
        pack[depth][x] -= taken
        return taken
    }

    /** Presses the snow at [x] on [depth] down to at most [deep]: a footstep. */
    fun tread(depth: Int, x: Int, deep: Float) {
        if (x in 0 until width && pack[depth][x] > deep) pack[depth][x] = deep
    }

    /** Lifts snow off a crest into the wind, as much as lies there. */
    fun gust(crest: Mark) {
        val lifted = (take(crest.depth, crest.x, 0.6f) + take(crest.depth, crest.x + 1, 0.4f)) * 18f + 8f
        repeat(lifted.toInt().coerceAtMost(26)) {
            grains += Grain(
                crest.x + random.nextFloat() * 4f - 2f, surface(crest.depth, crest.x) - random.nextFloat() * 1.5f,
                2f + wind * (1.4f + random.nextFloat() * 1.6f), -1f - random.nextFloat() * 2.5f,
                0f, 1.6f + random.nextFloat() * 2f, crest.depth,
            )
        }
    }

    /** Advances by [dt] seconds in fixed steps, with the pointer where [at] says, or away. */
    fun advance(dt: Float, at: Pointer?) {
        pointer = at
        owed += dt.coerceAtMost(0.25f)
        while (owed >= STEP) {
            owed -= STEP
            step(STEP)
        }
    }

    private fun step(dt: Float) {
        clock += dt
        // Wind that gusts: a slow swell, a quicker flutter on it, now and then a sharp push.
        wind = 3f + sin(clock * 0.11f) * 3.5f + sin(clock * 0.53f) * 1.2f + (sin(clock * 0.07f + 1f) * 4f).coerceAtLeast(0f)
        flakes.forEach { fall(it, dt) }
        grains.forEach { g ->
            g.age += dt
            g.vy += 9f * dt
            g.vx += (wind - g.vx) * 0.6f * dt
            g.x += g.vx * dt
            g.y += g.vy * dt
            // A grain that comes down on the snow again lies there.
            if (g.depth != Depth.FAR && g.y >= surface(g.depth, g.x.toInt()) && g.vy > 0f) {
                land(g.depth, g.x.toInt(), 0.05f)
                g.age = g.life
            }
        }
        grains.removeAll { it.age >= it.life || it.x < -4 || it.x > width + 4 }
        sweep()
        slide()
        settle(dt)
    }

    private fun fall(f: Flake, dt: Float) {
        val (terminal, carried, swayBy) = when (f.depth) {
            Depth.FAR -> Triple(4f, 0.35f, 0.6f)
            Depth.MID -> Triple(8.5f, 0.75f, 1.3f)
            else -> Triple(17f, 1.3f, 2.8f)
        }
        // Drag pulls each flake towards falling at its own speed with the wind. Lighter flakes follow the air faster.
        val drag = 1.6f / f.weight
        var targetX = wind * carried + sin(clock * (1.1f + f.depth * 0.3f) + f.sway) * swayBy
        var targetY = terminal * f.weight
        pointer?.let { p ->
            val dx = f.x - p.x
            val dy = f.y - p.y
            val d = sqrt(dx * dx + dy * dy)
            if (d < REACH && d > 0.01f) {
                // The air round a moving pointer goes with it, and a little out of its way.
                // A pointer at rest pushes nothing: the air only moves when it does.
                val k = 1f - d / REACH
                val push = 10f * min(1f, (abs(p.vx) + abs(p.vy)) / 30f)
                targetX += (p.vx * 0.7f + dx / d * push) * k
                targetY += (p.vy * 0.7f + dy / d * push) * k
            }
        }
        f.vx += (targetX - f.vx) * min(1f, drag * dt)
        f.vy += (targetY - f.vy) * min(1f, drag * dt)
        f.x += f.vx * dt
        f.y += f.vy * dt
        if (f.x >= width) f.x -= width
        if (f.x < 0) f.x += width
        val column = f.x.toInt().coerceIn(0, width - 1)
        val ground = if (f.depth == Depth.FAR) tops[Depth.FAR][column].toFloat() else surface(f.depth, column)
        if (f.y >= ground || f.y > height + 2) {
            if (f.depth != Depth.FAR && f.y < height) land(f.depth, column, if (f.depth == Depth.NEAR) 0.5f else 0.32f)
            f.y = -random.nextFloat() * 12f
            f.x = random.nextFloat() * width
            f.vx = wind * 0.5f
            f.vy = 0f
        } else if (f.y < -14f) {
            f.y = height.toFloat()
        }
    }

    private fun land(depth: Int, x: Int, amount: Float) {
        if (x !in 0 until width) return
        val most = if (depth == Depth.MID && cleared[x]) CLEARED else MAX_DEPTH
        pack[depth][x] = min(most, pack[depth][x] + amount)
    }

    /** A pointer dragged fast along the snow kicks it up. */
    private fun sweep() {
        val p = pointer ?: return
        val speed = abs(p.vx) + abs(p.vy)
        if (speed < 40f) return
        for (depth in intArrayOf(Depth.NEAR, Depth.MID)) {
            val x = p.x.toInt()
            if (abs(p.y - surface(depth, x)) > 3f) continue
            val lifted = take(depth, x, 0.3f) + take(depth, x - 1, 0.2f) + take(depth, x + 1, 0.2f)
            repeat((lifted * 12f).toInt()) {
                grains += Grain(
                    p.x + random.nextFloat() * 2f - 1f, surface(depth, x) - 1f,
                    p.vx * (0.3f + random.nextFloat() * 0.4f), -2f - random.nextFloat() * 4f + p.vy * 0.2f,
                    0f, 1f + random.nextFloat() * 1.5f, depth,
                )
            }
            return
        }
    }

    /** Snow slides off wherever a drift stands steeper than it can hold, a little of the excess each step. */
    private fun slide() {
        for (depth in intArrayOf(Depth.MID, Depth.NEAR)) {
            val lying = pack[depth]
            for (x in 1 until width) {
                val left = surface(depth, x - 1)
                val right = surface(depth, x)
                val drop = right - left
                if (abs(drop) <= REPOSE) continue
                val from = if (drop > 0) x - 1 else x
                val to = if (drop > 0) x else x - 1
                val moved = min(lying[from], (abs(drop) - REPOSE) * 0.25f)
                lying[from] -= moved
                lying[to] += moved
            }
            if (depth == Depth.MID) for (x in 0 until width) if (cleared[x] && lying[x] > CLEARED) lying[x] = CLEARED
        }
    }

    /** Lying snow settles and wastes away slowly, so it builds to a depth where what falls equals what goes. */
    private fun settle(dt: Float) {
        for (depth in intArrayOf(Depth.MID, Depth.NEAR)) {
            val lying = pack[depth]
            for (x in 0 until width) if (lying[x] > 0f) lying[x] = (lying[x] * (1f - 0.004f * dt) - 0.0006f * dt).coerceAtLeast(0f)
        }
    }

    private companion object {
        const val STEP = 1f / 60f
        const val REACH = 22f
        const val REPOSE = 0.9f
        const val CLEARED = 0.8f
        const val MAX_DEPTH = 7f
    }
}

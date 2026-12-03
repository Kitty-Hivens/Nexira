package dev.hivens.village

import java.time.LocalDateTime
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * The New Year's fireworks over the village: rockets rising from behind the houses on a trail of sparks, bursting at
 * the top of their climb into a ball, a ring or a falling golden willow, the sparks slowing, dropping and fading, some
 * of them glittering, and each burst lighting the scene in its colour for a moment.
 */
internal class Fireworks(private val width: Int, private val ground: IntArray, private val random: Random = Random(2027)) {

    class Rocket(var x: Float, var y: Float, var vx: Float, var vy: Float, val colour: Int, val kind: Int)
    class Spark(var x: Float, var y: Float, var vx: Float, var vy: Float, val colour: Int, var age: Float, val life: Float, val glitter: Boolean, val heavy: Boolean)

    val rockets = ArrayList<Rocket>()
    val sparks = ArrayList<Spark>()

    /** The light of the latest burst on the scene, fading fast, and its colour. */
    var flash = 0f
        private set
    var flashColour = 0
        private set

    /** A burst that can be heard: where it went off, and whether its sparks glitter on with a crackle. */
    class Boom(val x: Float, val y: Float, val crackles: Boolean)

    /** The bursts since the scene last listened, which it takes and clears. */
    val booms = ArrayList<Boom>()

    private var nextLaunch = 0f

    fun step(dt: Float, intensity: Float) {
        if (intensity > 0f) {
            nextLaunch -= dt
            if (nextLaunch <= 0f) {
                launch()
                // At full strength a rocket every half second or so, now and then a volley of several.
                nextLaunch = (0.2f + random.nextFloat() * 0.8f) / intensity.coerceAtLeast(0.05f)
                if (intensity > 0.6f && random.nextFloat() < 0.2f) repeat(2 + random.nextInt(3)) { launch() }
            }
        }
        rockets.forEach { r ->
            r.vy += GRAVITY * dt
            r.x += r.vx * dt
            r.y += r.vy * dt
            // The trail: a spark or two left behind, dim and short-lived.
            if (random.nextFloat() < 0.7f) sparks += Spark(r.x, r.y + 1f, random.nextFloat() - 0.5f, 2f, TRAIL, 0f, 0.4f + random.nextFloat() * 0.3f, glitter = false, heavy = false)
        }
        val bursting = rockets.filter { it.vy > -6f }
        bursting.forEach { burst(it) }
        rockets.removeAll(bursting)
        sparks.forEach { s ->
            s.age += dt
            val drag = if (s.heavy) 1.6f else 1.0f
            s.vx *= exp(-drag * dt)
            s.vy *= exp(-drag * dt)
            s.vy += (if (s.heavy) GRAVITY * 0.55f else GRAVITY * 0.3f) * dt
            s.x += s.vx * dt
            s.y += s.vy * dt
        }
        sparks.removeAll { it.age >= it.life }
        flash *= exp(-6f * dt)
    }

    private fun launch() {
        val x = random.nextInt(width / 8, width - width / 8)
        val colour = PALETTE[random.nextInt(PALETTE.size)]
        val kind = random.nextInt(3)
        rockets += Rocket(x.toFloat(), ground[x].toFloat() - 2f, (random.nextFloat() - 0.5f) * 8f, -(76f + random.nextFloat() * 22f), colour, kind)
    }

    private fun burst(r: Rocket) {
        val count = 60 + random.nextInt(40)
        var glitter = 0
        repeat(count) { k ->
            val angle = k * 6.2832f / count + random.nextFloat() * 0.2f
            val speed = when (r.kind) {
                RING -> 32f + random.nextFloat() * 3f
                WILLOW -> 16f + random.nextFloat() * 14f
                else -> 10f + random.nextFloat() * 28f
            }
            val colour = if (r.kind == WILLOW) GOLD else if (random.nextFloat() < 0.15f) WHITE else r.colour
            sparks += Spark(
                r.x, r.y, cos(angle) * speed, sin(angle) * speed, colour, 0f,
                life = if (r.kind == WILLOW) 2.8f + random.nextFloat() * 1.4f else 1.4f + random.nextFloat() * 1.0f,
                glitter = (random.nextFloat() < 0.3f).also { if (it) glitter++ },
                heavy = r.kind == WILLOW,
            )
        }
        booms += Boom(r.x, r.y, crackles = r.kind == WILLOW || glitter > count / 4)
        flash = 1f
        flashColour = if (r.kind == WILLOW) GOLD else r.colour
    }

    companion object {
        const val GRAVITY = 30f
        const val RING = 1
        const val WILLOW = 2

        private fun c(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r shl 16) or (g shl 8) or b

        val TRAIL = c(255, 214, 150)
        val GOLD = c(255, 196, 96)
        val WHITE = c(255, 250, 236)
        val PALETTE = intArrayOf(c(255, 84, 84), c(255, 196, 96), c(110, 230, 140), c(110, 170, 255), c(255, 120, 200), c(190, 130, 255))

        /**
         * How lively the fireworks are at [now], from 0 to 1: a first few rockets in the last seconds of the old year,
         * full from midnight for five minutes, then dying away over twenty.
         */
        fun intensity(now: LocalDateTime): Float {
            if (now.monthValue == 12 && now.dayOfMonth == 31) return if (now.hour == 23 && now.minute == 59 && now.second >= 50) 0.15f else 0f
            if (now.monthValue != 1 || now.dayOfMonth != 1 || now.hour != 0) return 0f
            val minutes = now.minute + now.second / 60f
            return when {
                minutes < 5f -> 1f
                minutes < 25f -> 1f - (minutes - 5f) / 20f
                else -> 0f
            }
        }
    }
}

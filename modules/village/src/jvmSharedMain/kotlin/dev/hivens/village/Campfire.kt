package dev.hivens.village

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * The village's campfire at [x], its pit's floor at [ground], on the middle layer, burning as it would in [light] to begin with: lit at dusk, burning through the
 * evening, dying to embers in the small hours and cold by morning, with a thin smoke from the ashes. A log thrown on
 * ([feed]) flares it up in a burst of sparks and keeps it going a while longer, by day as well, and a pointer swept past
 * it fans it. Stepped with the world, its sparks in art pixels.
 */
internal class Campfire(val x: Int, val ground: Int, light: Light, private val random: Random = Random(17)) {

    class Spark(var x: Float, var y: Float, var vx: Float, var vy: Float, var age: Float, val life: Float)

    val sparks = ArrayList<Spark>()

    /** How strongly it burns now: 0 cold, about 1 a good fire, up to [MOST] fed high. */
    var heat = scheduled(light)
        private set

    /** The flare of the last log thrown on, 1 at once and dying away within a second or two. */
    var flare = 0f
        private set

    /** How near the pointer is, 1 over the fire and falling away across the scene, for its sound. */
    var near = 0f
        private set

    /** How far the flames lean, in art pixels at their tips: with the wind, and wavering. */
    var lean = 0f
        private set

    private var clock = 0f

    /** What was put on since the scene last listened: a log each. */
    var fed = 0
        private set

    private var extra = 0f
    private var burst = 0
    private var sinceSpark = 0f
    private var sinceSmoke = 0f

    /** A log on the fire: it flares at once, throws sparks up, and burns brighter for a couple of minutes. */
    fun feed() {
        extra = (extra + 0.6f).coerceAtMost(MOST)
        flare = 1f
        fed++
        // The sparks of a burst go up over a few tenths of a second, not all at once in one clump.
        burst += 18 + random.nextInt(10)
    }

    /** Takes what was put on off the fire's hands, for the scene's ears. */
    fun listened() {
        fed = 0
    }

    /**
     * Advances by [dt] seconds in [light], the wind blowing at [wind], with the pointer at [pointer] in art pixels, and
     * puts its smoke into [smoke].
     */
    fun step(dt: Float, light: Light, wind: Float, pointer: SnowSim.Pointer?, smoke: MutableList<World.Puff>) {
        clock += dt
        lean = (wind * 0.12f).coerceIn(-1.5f, 1.5f) + sin(clock * 1.7f) * 0.6f + sin(clock * 4.1f) * 0.3f
        extra *= exp(-dt / 100f)
        flare *= exp(-dt * 2.2f)
        heat = (scheduled(light) + extra + flare * 0.3f).coerceAtMost(MOST)
        near = pointer?.let { exp(-abs(it.x - x) / 40f - abs(it.y - (ground - 4)) / 60f) } ?: 0f
        // A pointer swept fast close by fans the fire and lifts a few sparks.
        if (pointer != null && heat > 0.05f && abs(pointer.x - x) < 10f && abs(pointer.y - (ground - 4)) < 12f && abs(pointer.vx) + abs(pointer.vy) > 60f) {
            extra = (extra + dt * 0.25f).coerceAtMost(MOST)
            if (random.nextFloat() < dt * 20f) spark(burst = false)
        }
        repeat(minOf(burst, (dt * 70f).toInt().coerceAtLeast(1))) {
            spark(burst = true)
            burst--
        }
        sinceSpark += dt
        val every = if (heat > 0.25f) 0.55f / heat else Float.MAX_VALUE
        while (sinceSpark > every) {
            sinceSpark -= every
            spark(burst = false)
        }
        if (every == Float.MAX_VALUE) sinceSpark = 0f
        sparks.forEach { s ->
            s.age += dt
            s.vy += 6f * dt
            s.vx += (wind * 0.3f - s.vx) * dt + sin(s.age * 9f + s.x) * 6f * dt
            s.x += s.vx * dt
            s.y += s.vy * dt
        }
        sparks.removeAll { it.age >= it.life }
        // Embers and a cold pit smoke, thinly, and so does a burning fire, a little.
        sinceSmoke += dt
        val smokeEvery = when {
            heat <= 0f -> if (light.day < 0.6f) 1.6f else Float.MAX_VALUE
            heat < 0.4f -> 0.6f
            else -> 1.1f
        }
        if (sinceSmoke > smokeEvery) {
            sinceSmoke = 0f
            smoke += World.Puff(x + random.nextFloat() * 2f - 1f, ground - 4f - heat * 4f, 0f)
        }
    }

    private fun spark(burst: Boolean) {
        val up = if (burst) 22f + random.nextFloat() * 22f else 14f + random.nextFloat() * 12f
        sparks += Spark(
            x + random.nextFloat() * (if (burst) 6f else 4f) - (if (burst) 3f else 2f), ground - 3f - random.nextFloat() * heat * (if (burst) 5f else 3f),
            (random.nextFloat() - 0.5f) * (if (burst) 16f else 5f), -up,
            0f, 0.7f + random.nextFloat() * (if (burst) 1.2f else 0.8f),
        )
    }

    companion object {
        /** The hottest it gets, fed with several logs. */
        const val MOST = 1.6f

        /**
         * How the fire burns of itself in [light]: lit towards dusk, full through the evening and the first hours of the
         * night, dying to embers after one and out a little before dawn, cold through the day.
         */
        fun scheduled(light: Light): Float {
            val across = ((light.bodyX - 0.08f) / 0.84f).coerceIn(0f, 1f)
            return if (light.moon) {
                // The night runs from eight to six: full until one, embers by three, out by five.
                when {
                    across < 0.5f -> 1f
                    across < 0.7f -> 1f - (across - 0.5f) / 0.2f * 0.75f
                    across < 0.9f -> 0.25f * (1f - (across - 0.7f) / 0.2f)
                    else -> 0f
                }
            } else {
                // The day runs from six to eight: lit from about five, burning up by six.
                ((across - 0.78f) / 0.07f).coerceIn(0f, 1f)
            }
        }
    }
}

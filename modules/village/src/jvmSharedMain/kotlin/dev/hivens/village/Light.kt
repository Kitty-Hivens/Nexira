package dev.hivens.village

import java.time.Instant
import java.time.LocalDateTime
import java.time.MonthDay
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.sin

/**
 * How the village is lit at one moment. [phase] runs from -1, deep night, through 0, the sun or the moon on the
 * horizon, to 1, noon. [bodyX] and [bodyY] are where the sun stands by day and the moon by night, as shares of the
 * frame. [moonPhase] is 0 for a new moon to 0.5 for a full one and back towards 1.
 */
internal data class Light(
    val phase: Float,
    val bodyX: Float,
    val bodyY: Float,
    val moon: Boolean,
    val moonPhase: Float,
    val winter: Boolean,
    /** Whether it is the New Year's stretch, when the village dresses its tree and hangs its garlands. */
    val festive: Boolean = false,
) {
    /** How much day there is, 0 at night to 1 at noon. */
    val day: Float get() = phase.coerceAtLeast(0f)

    /** How deep the night is, 0 at dusk to 1 at midnight. */
    val night: Float get() = (-phase).coerceAtLeast(0f)

    /** The warm glow of a low sun, strongest on the horizon and gone at noon and at midnight. */
    val glow: Float get() = if (moon) (1f - night * 2.2f).coerceIn(0f, 1f) * 0.6f else (1f - day * 1.6f).coerceIn(0f, 1f)

    /** Whether windows, torches and fireflies are lit. */
    val dark: Boolean get() = phase < 0.25f

    companion object {
        /** Where the frame's horizon lies, as a share of its height. */
        const val HORIZON: Float = 0.66f

        private const val SUNRISE = 6.0
        private const val SUNSET = 20.0

        /**
         * The light at [now] by the local clock, with no location: the sun rises at six and sets at eight, crossing the
         * frame left to right, and the moon takes the night the same way. Winter from the first of December to the end
         * of February.
         */
        fun at(now: LocalDateTime): Light {
            val hour = now.hour + now.minute / 60.0 + now.second / 3600.0
            val sunUp = hour in SUNRISE..SUNSET
            val span = if (sunUp) SUNSET - SUNRISE else 24.0 - (SUNSET - SUNRISE)
            val since = if (sunUp) hour - SUNRISE else (hour - SUNSET + 24.0) % 24.0
            val t = (since / span).toFloat()
            val elevation = sin(PI * t).toFloat()
            val phase = if (sunUp) (elevation * 2.5f).coerceAtMost(1f) else -(elevation * 3f).coerceAtMost(1f)
            return Light(
                phase = phase,
                bodyX = 0.08f + 0.84f * t,
                bodyY = HORIZON - 0.05f - elevation * 0.44f,
                moon = !sunUp,
                moonPhase = moonPhase(now.atZone(ZoneId.systemDefault()).toInstant()),
                winter = isWinter(MonthDay.from(now)),
                festive = isFestive(MonthDay.from(now)),
            )
        }

        fun isWinter(day: MonthDay): Boolean = day.monthValue == 12 || day.monthValue <= 2

        /** From the twentieth of December to the fourteenth of January, past the old-style New Year. */
        fun isFestive(day: MonthDay): Boolean = day >= MonthDay.of(12, 20) || day <= MonthDay.of(1, 14)

        /** The moon's age as a share of its month, from a new moon of 6 January 2000. */
        fun moonPhase(at: Instant): Float {
            val days = (at.epochSecond - NEW_MOON_2000) / 86400.0
            val cycles = days / SYNODIC_MONTH
            return (cycles - floor(cycles)).toFloat()
        }

        private const val NEW_MOON_2000 = 947_182_440L
        private const val SYNODIC_MONTH = 29.530588853
    }
}

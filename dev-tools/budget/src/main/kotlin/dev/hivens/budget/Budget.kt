package dev.hivens.budget

import java.util.Locale

/** What a launcher may cost while nobody touches it. */
data class Budget(
    /** Frames drawn in a second. */
    val frames: Double,
    /** Processor time, in hundredths of one core. */
    val processor: Double,
    /** Memory resident, in megabytes. */
    val memory: Int,
)

/** What a launcher was seen to cost. [memory] is null where the system does not say. */
data class Cost(val frames: Double, val processor: Double, val memory: Int?)

/** One line of the verdict: what was measured, against what, and whether it holds. */
data class Line(val what: String, val measured: String, val limit: String, val holds: Boolean)

/** Holds [cost] to this budget. A cost nobody could measure does not hold: a check that looks at nothing passes always. */
fun Budget.judge(cost: Cost): List<Line> = listOf(
    Line("Frames a second", cost.frames.short(), frames.short(), cost.frames <= frames),
    Line("Processor, % of a core", cost.processor.short(), processor.short(), cost.processor <= processor),
    Line("Memory, MB", cost.memory?.toString() ?: "unknown", memory.toString(), cost.memory != null && cost.memory <= memory),
)

internal fun Double.short(): String = String.format(Locale.ROOT, "%.1f", this)

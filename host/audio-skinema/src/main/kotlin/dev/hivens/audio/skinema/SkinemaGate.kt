package dev.hivens.audio.skinema

/**
 * Whether skinema may decode, set once at boot from the modules a person switched off in the recovery, before the first
 * window. Everything that opens a player asks, and shows what it shows for a file it cannot open where the answer is no,
 * so a launcher whose media libraries are broken starts.
 */
object SkinemaGate {
    @Volatile
    var enabled: Boolean = true
}

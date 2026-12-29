package dev.hivens.recovery.api

/**
 * The interface's starts over after a crash this run, see [RecoveryKeys.Restarts]: [count] of them, and whether the last
 * came [again], before the interface had come up and stayed up since the one before.
 */
data class InterfaceRestarts(val count: Int = 0, val again: Boolean = false)

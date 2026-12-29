package dev.hivens.player.api

import dev.hivens.module.api.ModuleContribution
import dev.hivens.services.LevelServices
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicLong

/**
 * Something that plays, brought by a module: the music, a wallpaper with sound. A kind of contribution the player
 * module takes.
 */
interface PlayerContribution : ModuleContribution {
    /** The player, made once for the app with [services], its own module's, and [scope], cancelled when the module goes. */
    fun open(services: LevelServices, scope: CoroutineScope): ChannelPlayer
}

/**
 * A player that can hold the channel. It asks for the channel through [claim] and learns through [hold] whether it has
 * it. A player that sounds without asking plays beside the channel, and nothing here touches it.
 */
interface ChannelPlayer {
    val claim: ChannelClaim

    /** What it plays, shown while it holds the channel. */
    val now: StateFlow<NowPlaying>

    /** Whether [PlayerCommand.Open] and [PlayerCommand.Enqueue] are for it. */
    val opensFiles: Boolean get() = false

    /** Carries out [command]. Returns at once. */
    fun run(command: PlayerCommand)

    /**
     * It holds the channel now, or no longer does. Without the channel a player makes no sound and stays where it was.
     * Getting the channel back does not start it.
     */
    fun hold(held: Boolean)
}

/** A player's claim on the channel. The latest to [take] holds it. When that one lets go, the one before it does. */
class ChannelClaim {
    private val state = MutableStateFlow(NONE)

    /** How recent the claim is: higher holds, and [NONE] does not ask. */
    val order: StateFlow<Long> = state.asStateFlow()

    /** Asks for the channel, ahead of every other player. */
    fun take() {
        state.value = latest.incrementAndGet()
    }

    /** Asks for the channel behind every player that took it: something is loaded, and nobody started it. */
    fun standBy() {
        state.value = STANDING_BY
    }

    /** Asks for nothing. */
    fun drop() {
        state.value = NONE
    }

    companion object {
        const val NONE: Long = 0L
        private const val STANDING_BY = 1L
        private val latest = AtomicLong(STANDING_BY)
    }
}

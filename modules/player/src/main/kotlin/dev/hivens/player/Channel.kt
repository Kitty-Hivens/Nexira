package dev.hivens.player

import dev.hivens.player.api.ChannelClaim
import dev.hivens.player.api.ChannelPlayer
import dev.hivens.player.api.NowPlaying
import dev.hivens.player.api.PlayerAbility
import dev.hivens.player.api.PlayerCommand
import dev.hivens.player.api.PlayerStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.slf4j.LoggerFactory

/**
 * The one channel over [players]. The player whose claim is the latest holds it, and [now] is what that one plays.
 *
 * Who holds it is worked out from the claims alone and is stored nowhere, so a player that lets go gives the channel to
 * whoever had it before, and there is no history to keep right.
 *
 * The volume and the repeat of a channel nobody holds are those of the player that opens files, which will hold it next.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class Channel(private val players: StateFlow<List<ChannelPlayer>>, scope: CoroutineScope) {

    private val holder: Flow<ChannelPlayer?> = players.flatMapLatest { all ->
        if (all.isEmpty()) flowOf(null) else combine(all.map { it.claim.order }) { holderOf(all) }
    }.distinctUntilChanged()

    val now: StateFlow<NowPlaying> =
        combine(holder, players, ::Pair).flatMapLatest { (held, all) -> held?.now ?: all.opener()?.now?.map(::idle) ?: flowOf(NowPlaying()) }.stateIn(scope, SharingStarted.Eagerly, NowPlaying())

    init {
        val _ = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            var held: ChannelPlayer? = null
            holder.collect { next ->
                // The one before is quiet before the next is told it may sound.
                held?.let { tell(it, false) }
                next?.let { tell(it, true) }
                held = next
            }
        }
    }

    fun run(command: PlayerCommand) {
        val all = players.value
        // The holder is asked for as the command arrives. The flow above can be a step behind a claim just made.
        val target = when (command) {
            is PlayerCommand.Open, is PlayerCommand.Enqueue -> all.opener()
            is PlayerCommand.SetVolume, is PlayerCommand.SetRepeat -> holderOf(all) ?: all.opener()
            else -> holderOf(all)
        } ?: return
        guarded(target) { target.run(command) }
    }

    /** The headphones went, and what they played would go on out loud. A live stream has no pause and does. */
    fun outputLost() {
        val playing = now.value
        if (playing.status == PlayerStatus.Playing && PlayerAbility.Pause in playing.can) run(PlayerCommand.Pause)
    }

    private fun tell(player: ChannelPlayer, held: Boolean) = guarded(player) { player.hold(held) }

    /** A player may be a jar's, and one that throws must not take the channel down for the rest. */
    private inline fun guarded(player: ChannelPlayer, call: () -> Unit) {
        try {
            call()
        } catch (e: Exception) {
            log.warn("The player {} failed", player.javaClass.name, e)
        }
    }

    private companion object {
        val log = LoggerFactory.getLogger(Channel::class.java)

        fun List<ChannelPlayer>.opener(): ChannelPlayer? = firstOrNull { it.opensFiles }

        /** What an empty channel shows of [player]: how it is set, and nothing it plays. */
        fun idle(player: NowPlaying) = NowPlaying(volume = player.volume, repeat = player.repeat)

        fun holderOf(all: List<ChannelPlayer>): ChannelPlayer? =
            all.maxByOrNull { it.claim.order.value }?.takeIf { it.claim.order.value != ChannelClaim.NONE }
    }
}

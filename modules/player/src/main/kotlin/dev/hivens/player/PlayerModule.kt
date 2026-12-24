package dev.hivens.player

import dev.hivens.audio.api.AudioApi
import dev.hivens.audio.api.AudioOutput
import dev.hivens.module.ApiVersion
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings
import dev.hivens.module.api.TakenContributions
import dev.hivens.module.api.ofKind
import dev.hivens.playback.api.PlaybackApi
import dev.hivens.player.api.NowPlaying
import dev.hivens.player.api.PlayerApi
import dev.hivens.player.api.PlayerContribution
import dev.hivens.player.api.PlayerKeys
import dev.hivens.player.api.PlayerRemote
import dev.hivens.scope.KeyContribution
import dev.hivens.scope.ModuleKeys
import dev.hivens.scope.command
import dev.hivens.scope.flowSource
import dev.hivens.scope.service
import dev.hivens.services.ScopeLevel
import dev.hivens.services.find
import dev.hivens.services.get
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.job
import kotlinx.coroutines.launch

/** The channel over every player the modules bring. */
object PlayerModule : CompiledModule {
    override val id: String = PlayerApi.ID
    override val name: String = "player.name"
    override val strings: ModuleStrings = ModuleStrings.resources(PlayerModule::class.java, PlayerApi.ID)
    override val provides: Map<String, ApiVersion> = mapOf(PlayerApi.ID to PlayerApi.VERSION)
    override val requires: Map<String, ApiVersion> = mapOf(PlaybackApi.ID to PlaybackApi.VERSION)

    // Without it nobody says that the headphones are gone, and the music goes on.
    override val uses: Map<String, ApiVersion> = mapOf(AudioApi.ID to AudioApi.VERSION)
    override val contributionKinds: List<Class<out ModuleContribution>> = listOf(PlayerContribution::class.java, PlayerRemote::class.java)
    override val contributions: List<ModuleContribution> = listOf(PlayerModuleKeys)
}

internal object PlayerModuleKeys : KeyContribution {
    override val id: String = "player.keys"
    override val label: String = "Player"

    override fun declare(keys: ModuleKeys) {
        keys.service(ScopeLevel.App) { context ->
            val taken = context.services.find<TakenContributions>()?.all ?: MutableStateFlow(emptyList())
            val scope = context.coroutineScope
            val players = Contributed(taken, scope, { it.ofKind<PlayerContribution>() }) { player, own -> player.item.open(player.services, own) }
            val channel = Channel(players.all, scope)
            val lost = AudioOutput.found.onLost(channel::outputLost)
            val _ = scope.coroutineContext.job.invokeOnCompletion { lost.close() }
            // Off the caller, which is drawing: a remote opens a connection to the desktop.
            val _ = scope.launch(Dispatchers.IO) {
                val _ = Contributed(taken, scope, { it.ofKind<PlayerRemote>() }) { remote, own -> remote.item.follow(channel.now, channel::run, remote.services, own) }
            }
            channel
        }
        keys.source(PlayerKeys.Now, sample = { NowPlaying() }) { app -> flowSource(app.services.get<Channel>().now) }
        keys.command(PlayerKeys.Do) { app -> command(app.services.get<Channel>()::run) }
    }
}

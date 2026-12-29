package dev.hivens.media.session

import dev.hivens.app.information.api.AppInformation
import dev.hivens.app.information.api.AppInformationApi
import dev.hivens.libsound.MediaSession
import dev.hivens.libsound.SessionConfig
import dev.hivens.libsound.session.MediaSessions
import dev.hivens.module.ApiVersion
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.HostFiles
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings
import dev.hivens.playback.api.PlaybackApi
import dev.hivens.player.api.NowPlaying
import dev.hivens.player.api.PlayerApi
import dev.hivens.player.api.PlayerCommand
import dev.hivens.player.api.PlayerRemote
import dev.hivens.scope.KeyContribution
import dev.hivens.scope.ModuleKeys
import dev.hivens.services.LevelServices
import dev.hivens.services.find
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** The channel in the desktop's media controls. */
object MediaSessionModule : CompiledModule {
    /** Where the covers are written for the desktop to read, under the data directory, as before the module. */
    const val COVERS: String = "media-session"

    override val id: String = "nexira.media.session"
    override val name: String = "media.session.name"
    override val strings: ModuleStrings = ModuleStrings.resources(MediaSessionModule::class.java, id)
    override val requires: Map<String, ApiVersion> =
        mapOf(PlayerApi.ID to PlayerApi.VERSION, PlaybackApi.ID to PlaybackApi.VERSION, AppInformationApi.ID to AppInformationApi.VERSION)
    override val contributions: List<ModuleContribution> = listOf(Files, DesktopRemote)

    private object Files : KeyContribution {
        override val id: String = "media.session.files"
        override val label: String = "Media session"
        override fun declare(keys: ModuleKeys) = keys.files(COVERS)
    }
}

internal object DesktopRemote : PlayerRemote {
    override val id: String = "media.session"
    override val label: String = "media.session.name"

    override fun follow(now: StateFlow<NowPlaying>, run: (PlayerCommand) -> Unit, services: LevelServices, scope: CoroutineScope) {
        val covers = services.find<HostFiles>()?.claimed(MediaSessionModule.COVERS)?.let(::Covers)
        val _ = scope.launch { Published(::openSession, covers?.let { it::urlOf } ?: { null }, run).follow(now) }
    }

    private fun openSession(): MediaSession? {
        val launcher = AppInformation.found
        return MediaSessions.open(SessionConfig(applicationName = launcher.name, identity = launcher.name, desktopEntry = launcher.desktopEntry))
    }
}

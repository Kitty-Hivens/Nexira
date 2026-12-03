package dev.hivens.players

import dev.hivens.core.api.HostApis
import dev.hivens.i18n.api.I18nApi
import dev.hivens.look.cursor.api.CursorApi
import dev.hivens.look.icon.api.IconApi
import dev.hivens.look.manager.api.LookApi
import dev.hivens.look.motion.api.MotionApi
import dev.hivens.look.surface.api.SurfaceApi
import dev.hivens.themes.api.ThemesApi
import dev.hivens.widget.api.CompiledModule
import dev.hivens.widget.api.ModuleContribution
import dev.hivens.widget.api.ModuleStrings
import dev.hivens.widget.api.WidgetRegistry
import dev.hivens.widget.model.ApiVersion

/**
 * The music players as the application carries them: compiled in, and brought in by a document that names [ID]. It
 * brings the player widgets `home.new.player.*` and the small control `home.new.playback.mini`, which read and drive the
 * one player whatever plays sound where the launcher runs answers, and keeps the copies of the tracks a player picked
 * with no path of their own under the launcher's data directory.
 */
object PlayersModule : CompiledModule {
    const val ID: String = "nexira.players"

    override val id: String = ID
    override val name: String = "players.name"
    override val strings: ModuleStrings = ModuleStrings.resources(PlayersModule::class.java, ID)

    // The host offers where the launcher keeps its files, which the picked tracks are copied under, with the engine.
    override val requires: Map<String, ApiVersion> = mapOf(HostApis.ENGINE to ApiVersion(1, 0))

    // The words by the language module, the look the kit reads and the colour a cover seeds a card with, each read where
    // it is brought in.
    override val uses: Map<String, ApiVersion> = mapOf(
        ThemesApi.ID to ThemesApi.VERSION,
        I18nApi.ID to I18nApi.VERSION,
        LookApi.ID to LookApi.VERSION,
        MotionApi.ID to MotionApi.VERSION,
        SurfaceApi.ID to SurfaceApi.VERSION,
        IconApi.ID to IconApi.VERSION,
        CursorApi.ID to CursorApi.VERSION,
    )
    override val contributions: List<ModuleContribution> = listOf(PlayersKeys)
    override val widgets: WidgetRegistry get() = playersWidgets
}

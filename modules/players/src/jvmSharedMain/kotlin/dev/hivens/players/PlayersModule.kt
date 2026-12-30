package dev.hivens.players

import dev.hivens.app.files.api.AppFilesApi
import dev.hivens.ui.nx.NxUi
import dev.hivens.filepicker.api.FilePickerApi
import dev.hivens.i18n.api.I18nApi
import dev.hivens.look.cursor.api.CursorApi
import dev.hivens.look.icon.api.IconApi
import dev.hivens.look.manager.api.LookApi
import dev.hivens.look.motion.api.MotionApi
import dev.hivens.look.surface.api.SurfaceApi
import dev.hivens.playback.api.PlaybackApi
import dev.hivens.player.api.PlayerApi
import dev.hivens.themes.api.ThemesApi
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings
import dev.hivens.widget.api.widgetsOf
import dev.hivens.module.ApiVersion

/**
 * The music players as the application carries them: compiled in. It
 * brings the player widgets `home.new.player.*` and the small control `home.new.playback.mini`, which read and drive the
 * channel of the player module, and keeps the copies of the tracks a player picked
 * with no path of their own under the launcher's data directory.
 */
object PlayersModule : CompiledModule {
    const val ID: String = "nexira.players"

    override val id: String = ID
    override val name: String = "players.name"
    override val strings: ModuleStrings = ModuleStrings.resources(PlayersModule::class.java, ID)

    // The host offers where the launcher keeps its files, which the picked tracks are copied under, with the engine.

    // The words by the language module, the look the kit reads and the colour a cover seeds a card with, each read where
    // it is brought in.
    /** What it draws with, so a change to the components is a version it can be refused on. */
    override val requires: Map<String, ApiVersion> = mapOf(NxUi.ID to NxUi.VERSION, PlayerApi.ID to PlayerApi.VERSION)

    override val uses: Map<String, ApiVersion> = mapOf(
        AppFilesApi.ID to AppFilesApi.VERSION,
        PlaybackApi.ID to PlaybackApi.VERSION,
        ThemesApi.ID to ThemesApi.VERSION,
        FilePickerApi.ID to FilePickerApi.VERSION,
        I18nApi.ID to I18nApi.VERSION,
        LookApi.ID to LookApi.VERSION,
        MotionApi.ID to MotionApi.VERSION,
        SurfaceApi.ID to SurfaceApi.VERSION,
        IconApi.ID to IconApi.VERSION,
        CursorApi.ID to CursorApi.VERSION,
    )
    override val contributions: List<ModuleContribution> = listOf(PlayersKeys, widgetsOf(playersWidgets))
}

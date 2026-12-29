package dev.hivens.media.player

import dev.hivens.i18n.api.I18nApi
import dev.hivens.look.cursor.api.CursorApi
import dev.hivens.look.icon.api.IconApi
import dev.hivens.look.manager.api.LookApi
import dev.hivens.look.motion.api.MotionApi
import dev.hivens.look.surface.api.SurfaceApi
import dev.hivens.media.api.MediaApi
import dev.hivens.media.player.generated.MediaWidgetRegistry
import dev.hivens.module.ApiVersion
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings
import dev.hivens.playback.api.PlaybackApi
import dev.hivens.sound.api.SoundApi
import dev.hivens.system.api.SystemApi
import dev.hivens.ui.layers.UiLayersApi
import dev.hivens.ui.nx.NxUi
import dev.hivens.video.api.VideoApi
import dev.hivens.video.fetch.api.VideoFetchApi
import dev.hivens.widget.api.widgetsOf

/**
 * The video player. It answers the media API and brings the widgets that play: `media.video` in place, `media.fullscreen`,
 * the resident that draws the window's video over everything, and the placed player `home.new.video`.
 */
object MediaModule : CompiledModule {
    override val id: String = MediaApi.ID
    override val name: String = "media.name"
    override val strings: ModuleStrings = ModuleStrings.resources(MediaModule::class.java, MediaApi.ID)
    override val provides: Map<String, ApiVersion> = mapOf(MediaApi.ID to MediaApi.VERSION)
    override val requires: Map<String, ApiVersion> = mapOf(
        VideoApi.ID to VideoApi.VERSION,
        VideoFetchApi.ID to VideoFetchApi.VERSION,
        NxUi.ID to NxUi.VERSION,
        UiLayersApi.ID to UiLayersApi.VERSION,
    )

    // A video is a playback, and no engine of those is asked for one. The rest is the look, the words, and the window and
    // the browser of the system.
    override val uses: Map<String, ApiVersion> = mapOf(
        PlaybackApi.ID to PlaybackApi.VERSION,
        SystemApi.ID to SystemApi.VERSION,
        I18nApi.ID to I18nApi.VERSION,
        LookApi.ID to LookApi.VERSION,
        MotionApi.ID to MotionApi.VERSION,
        SurfaceApi.ID to SurfaceApi.VERSION,
        IconApi.ID to IconApi.VERSION,
        CursorApi.ID to CursorApi.VERSION,
        SoundApi.ID to SoundApi.VERSION,
    )
    override val contributions: List<ModuleContribution> = listOf(MediaKeysContribution, widgetsOf(MediaWidgetRegistry))
}

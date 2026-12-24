package dev.hivens.media.player

import dev.hivens.system.api.SystemApi
import dev.hivens.audio.api.AudioApi
import dev.hivens.ui.nx.NxUi
import dev.hivens.ui.layers.UiLayersApi
import dev.hivens.i18n.api.I18nApi
import dev.hivens.look.cursor.api.CursorApi
import dev.hivens.look.icon.api.IconApi
import dev.hivens.look.manager.api.LookApi
import dev.hivens.look.motion.api.MotionApi
import dev.hivens.look.surface.api.SurfaceApi
import dev.hivens.media.api.MediaApi
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings
import dev.hivens.widget.api.widgetsOf
import dev.hivens.module.ApiVersion

/**
 * The media module as the application carries it: compiled in. It
 * answers the media API, the video shown over each window, and brings the widgets that play: `media.video` in place,
 * `media.fullscreen`, the resident that draws the window's video over everything, and the placed player `home.new.video`.
 * What it plays it fetches itself, into the launcher's data directory.
 */
object MediaModule : CompiledModule {
    override val id: String = MediaApi.ID
    override val name: String = "media.name"
    override val strings: ModuleStrings = ModuleStrings.resources(MediaModule::class.java, MediaApi.ID)
    override val provides: Map<String, ApiVersion> = mapOf(MediaApi.ID to MediaApi.VERSION)

    // The engine's transfers a video is fetched with and where the launcher keeps its files, which the host offers it.
    override val requires: Map<String, ApiVersion> = mapOf(
        NxUi.ID to NxUi.VERSION,
        UiLayersApi.ID to UiLayersApi.VERSION,
    )

    // The words by the language module, the look the kit reads, and where a video's sound leaves, each read where it
    // is brought in. Audio is `uses` rather than `requires` on purpose: a build with no provider for it still plays,
    // on the line the player opens for itself, which is what the contract's null answer means.
    override val uses: Map<String, ApiVersion> = mapOf(
        SystemApi.ID to SystemApi.VERSION,
        AudioApi.ID to AudioApi.VERSION,
        I18nApi.ID to I18nApi.VERSION,
        LookApi.ID to LookApi.VERSION,
        MotionApi.ID to MotionApi.VERSION,
        SurfaceApi.ID to SurfaceApi.VERSION,
        IconApi.ID to IconApi.VERSION,
        CursorApi.ID to CursorApi.VERSION,
    )

    override val contributions: List<ModuleContribution> = listOf(MediaKeysContribution, widgetsOf(mediaWidgets))
}

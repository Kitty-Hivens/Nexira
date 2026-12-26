package dev.hivens.content.kit

import dev.hivens.ui.nx.NxUi
import dev.hivens.ui.layers.UiLayersApi
import dev.hivens.catalogue.api.CatalogueApi
import dev.hivens.i18n.api.I18nApi
import dev.hivens.launch.api.LaunchApi
import dev.hivens.look.icon.api.IconApi
import dev.hivens.look.manager.api.LookApi
import dev.hivens.look.motion.api.MotionApi
import dev.hivens.look.surface.api.SurfaceApi
import dev.hivens.media.api.MediaApi
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings
import dev.hivens.module.ApiVersion

/**
 * The parts the pages of content share, as the application carries them: compiled in. It brings no widget, no screen and no key: a loader's own mark, how
 * long ago something happened, a gallery of shots with its lightbox, and a picture loaded ahead of being drawn. It
 * carries the words they say.
 */
object ContentKitModule : CompiledModule {
    const val ID: String = "nexira.content.kit"

    override val id: String = ID
    override val name: String = "content.kit.name"
    override val strings: ModuleStrings = ModuleStrings.resources(ContentKitModule::class.java, ID)

    // Offered by its id, so a page that draws with it requires it and brings it in.
    override val version: ApiVersion = ApiVersion(1, 0)

    // Each read where it is brought in: the catalogue's shots the gallery is built from, the player a shot that is a
    // video plays in, the words by the language module and the look the kit draws in.
    override val requires: Map<String, ApiVersion> = mapOf(
        NxUi.ID to NxUi.VERSION,
        UiLayersApi.ID to UiLayersApi.VERSION,
    )

    override val uses: Map<String, ApiVersion> = mapOf(
        CatalogueApi.ID to CatalogueApi.VERSION,
        MediaApi.ID to MediaApi.VERSION,
        // The mark of a loader, brought with it.
        LaunchApi.ID to LaunchApi.VERSION,
        I18nApi.ID to I18nApi.VERSION,
        LookApi.ID to LookApi.VERSION,
        MotionApi.ID to MotionApi.VERSION,
        SurfaceApi.ID to SurfaceApi.VERSION,
        IconApi.ID to IconApi.VERSION,
    )
    override val contributions: List<ModuleContribution> = emptyList()
}

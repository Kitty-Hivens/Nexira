package hivens.content.kit

import hivens.catalogue.api.CatalogueApi
import hivens.i18n.api.I18nApi
import hivens.look.icon.api.IconApi
import hivens.look.manager.api.LookApi
import hivens.look.motion.api.MotionApi
import hivens.look.surface.api.SurfaceApi
import hivens.media.api.MediaApi
import hivens.widget.api.CompiledModule
import hivens.widget.api.ModuleContribution
import hivens.widget.api.ModuleStrings
import hivens.widget.model.ApiVersion

/**
 * The parts the pages of content share, as the application carries them: compiled in, and brought in by a document
 * that names [ID] or by a module that requires it. It brings no widget, no screen and no key: a loader's own mark, how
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

    // Each read where it is brought in: the catalogue's shots the gallery is built from, the window's video a shot that
    // is a video opens in, the words by the language module and the look the kit draws in.
    override val uses: Map<String, ApiVersion> = mapOf(
        CatalogueApi.ID to CatalogueApi.VERSION,
        MediaApi.ID to MediaApi.VERSION,
        I18nApi.ID to I18nApi.VERSION,
        LookApi.ID to LookApi.VERSION,
        MotionApi.ID to MotionApi.VERSION,
        SurfaceApi.ID to SurfaceApi.VERSION,
        IconApi.ID to IconApi.VERSION,
    )
    override val contributions: List<ModuleContribution> = emptyList()
}

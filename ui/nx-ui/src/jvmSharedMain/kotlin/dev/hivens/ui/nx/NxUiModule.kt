package dev.hivens.ui.nx

import dev.hivens.module.ApiVersion
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings
import dev.hivens.i18n.api.I18nApi
import dev.hivens.look.colour.api.ColourApi
import dev.hivens.look.cursor.api.CursorApi
import dev.hivens.look.feedback.api.FeedbackApi
import dev.hivens.look.icon.api.IconApi
import dev.hivens.look.manager.api.LookApi
import dev.hivens.look.motion.api.MotionApi
import dev.hivens.look.shape.api.ShapeApi
import dev.hivens.look.sound.api.SoundApi
import dev.hivens.look.stroke.api.StrokeApi
import dev.hivens.look.surface.api.SurfaceApi
import dev.hivens.look.timing.api.TimingApi
import dev.hivens.look.type.api.TypeApi
import dev.hivens.ui.layers.UiLayersApi

/**
 * The component library as the application carries it: compiled in, and carrying nothing but the
 * components other modules call.
 *
 * It contributes no keys, no widgets and no settings, and it is a module all the same: what it
 * publishes is [NxUi], whose packages a module that names it is shown and whose components it then
 * calls as ordinary Compose. Thirty-two parts of this launcher draw with it, and until this existed
 * every one of them reached it with nothing declared on either side.
 *
 * What it requires is what it reads from: the look manager it reads an axis through, the eleven axes
 * themselves, and the layers a popup or a dialog stands in. Nothing waits for it, since it answers nothing,
 * and a module that names it gets the components.
 */
object NxUiModule : CompiledModule {
    override val id: String = NxUi.ID

    override val name: String = "nx.ui.name"

    override val strings: ModuleStrings = ModuleStrings.resources(NxUiModule::class.java, NxUi.ID)

    override val provides: Map<String, ApiVersion> = mapOf(NxUi.ID to NxUi.VERSION)

    override val requires: Map<String, ApiVersion> = mapOf(
        LookApi.ID to LookApi.VERSION,
        ColourApi.ID to ColourApi.VERSION,
        MotionApi.ID to MotionApi.VERSION,
        ShapeApi.ID to ShapeApi.VERSION,
        StrokeApi.ID to StrokeApi.VERSION,
        SurfaceApi.ID to SurfaceApi.VERSION,
        TimingApi.ID to TimingApi.VERSION,
        FeedbackApi.ID to FeedbackApi.VERSION,
        TypeApi.ID to TypeApi.VERSION,
        IconApi.ID to IconApi.VERSION,
        CursorApi.ID to CursorApi.VERSION,
        SoundApi.ID to SoundApi.VERSION,
        UiLayersApi.ID to UiLayersApi.VERSION,
    )

    // The language, which the menu of a text field is in. Without it each item is shown as its key.
    override val uses: Map<String, ApiVersion> = mapOf(I18nApi.ID to I18nApi.VERSION)

    override val contributions: List<ModuleContribution> = emptyList()
}

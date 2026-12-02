package hivens.sky

import hivens.background.api.BackgroundApi
import hivens.look.cursor.api.CursorApi
import hivens.look.motion.api.MotionApi
import hivens.look.sound.api.SoundApi
import hivens.places.api.PlacesApi
import hivens.widget.api.CompiledModule
import hivens.widget.api.ModuleContribution
import hivens.widget.api.ModuleStrings
import hivens.widget.api.WidgetRegistry
import hivens.widget.model.ApiVersion

/**
 * The sky as the application carries it: compiled in, and brought in by a document that names [ID]. It brings the sky
 * navigation over the places the modules contribute, and the wordmark. It does not run without places, and it marks
 * its panels on the background's ledges, moves by the look's motion, points and sounds by the look where they are there.
 */
object SkyModule : CompiledModule {
    const val ID: String = "nexira.sky"

    override val id: String = ID
    override val name: String = SkyWords.NAME
    override val strings: ModuleStrings = SkyWords.shipped()
    override val requires: Map<String, ApiVersion> = mapOf(PlacesApi.ID to PlacesApi.VERSION)
    override val uses: Map<String, ApiVersion> = mapOf(
        BackgroundApi.ID to BackgroundApi.VERSION,
        MotionApi.ID to MotionApi.VERSION,
        CursorApi.ID to CursorApi.VERSION,
        SoundApi.ID to SoundApi.VERSION,
    )
    override val contributions: List<ModuleContribution> = emptyList()
    override val widgets: WidgetRegistry get() = skyWidgets
}

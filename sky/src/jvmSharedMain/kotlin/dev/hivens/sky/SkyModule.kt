package dev.hivens.sky

import dev.hivens.background.api.BackgroundApi
import dev.hivens.look.cursor.api.CursorApi
import dev.hivens.look.motion.api.MotionApi
import dev.hivens.look.sound.api.SoundApi
import dev.hivens.places.api.PlacesApi
import dev.hivens.widget.api.CompiledModule
import dev.hivens.widget.api.ModuleContribution
import dev.hivens.widget.api.ModuleStrings
import dev.hivens.widget.api.WidgetRegistry
import dev.hivens.widget.model.ApiVersion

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

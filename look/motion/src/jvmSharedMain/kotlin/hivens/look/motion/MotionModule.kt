package hivens.look.motion

import hivens.look.manager.api.LookApi
import hivens.look.motion.api.Motion
import hivens.look.motion.api.MotionApi
import hivens.widget.api.CompiledModule
import hivens.widget.api.ModuleContribution
import hivens.widget.api.ModuleStrings
import hivens.widget.model.ApiVersion

/**
 * The motion axis as the application carries it: compiled in, and read by the look manager whether a
 * document names it or not. It brings the axis [Motion] and nothing else: no keys, no settings, no
 * provider. Which provider answers it is the manager's to pick.
 */
object MotionModule : CompiledModule {
    override val id: String = MotionApi.ID
    override val name: String = Motion.label
    override val strings: ModuleStrings = ModuleStrings.resources(MotionModule::class.java, MotionApi.ID)
    override val provides: Map<String, ApiVersion> = mapOf(MotionApi.ID to MotionApi.VERSION)

    // The API's own object lives in the API's package, so the package is read off it.
    override val apiPackages: Map<String, Set<String>> = mapOf(MotionApi.ID to setOf(MotionApi::class.java.name.substringBeforeLast('.')))
    override val requires: Map<String, ApiVersion> = mapOf(LookApi.ID to LookApi.VERSION)
    override val contributions: List<ModuleContribution> = listOf(Motion)
}

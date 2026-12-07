package dev.hivens.look.motion

import dev.hivens.look.manager.api.LookApi
import dev.hivens.look.motion.api.Motion
import dev.hivens.look.motion.api.MotionApi
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings
import dev.hivens.module.ApiVersion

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

    override val requires: Map<String, ApiVersion> = mapOf(LookApi.ID to LookApi.VERSION)
    override val contributions: List<ModuleContribution> = listOf(Motion)
}

package dev.hivens.backgrounds.tilt

import dev.hivens.background.api.BackgroundApi
import dev.hivens.module.ApiVersion
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings

/** The parallax by the tilt of the phone. */
object BackgroundsTiltModule : CompiledModule {
    override val id: String = "nexira.backgrounds.tilt"
    override val name: String = "backgrounds.tilt.name"
    override val strings: ModuleStrings = ModuleStrings.resources(BackgroundsTiltModule::class.java, id)
    override val requires: Map<String, ApiVersion> = mapOf(BackgroundApi.ID to BackgroundApi.VERSION)
    override val contributions: List<ModuleContribution> = listOf(PhoneTilt)
}

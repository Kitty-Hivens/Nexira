package dev.hivens.app.information

import dev.hivens.app.information.api.AppInformationApi
import dev.hivens.module.ApiVersion
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings

/**
 * The provider of [AppInformationApi] that says the launcher is Nexira.
 *
 * It carries no contribution. Its answer is registered as a service of the contract's own interface
 * and the contract finds it there, so a reader names the API and never this module.
 */
public object AppInformationModule : CompiledModule {
    override val id: String = "nexira.app.information.nexira"
    override val name: String = "module.app.information"
    override val strings: ModuleStrings = ModuleStrings.resources(AppInformationModule::class.java, id)
    override val provides: Map<String, ApiVersion> = mapOf(AppInformationApi.ID to AppInformationApi.VERSION)
    override val contributions: List<ModuleContribution> = emptyList()
}

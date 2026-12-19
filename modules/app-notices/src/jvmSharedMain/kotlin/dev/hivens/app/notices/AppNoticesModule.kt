package dev.hivens.app.notices

import dev.hivens.app.notices.api.AppNoticesApi
import dev.hivens.module.ApiVersion
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings

/**
 * The provider of [AppNoticesApi] that reads what the assembly's build wrote.
 *
 * It carries no contribution. Its answer is registered as a service of the contract's own interface and the contract
 * finds it there, so a reader names the API and never this module.
 */
public object AppNoticesModule : CompiledModule {
    override val id: String = "nexira.app.notices.nexira"
    override val name: String = "module.app.notices"
    override val strings: ModuleStrings = ModuleStrings.resources(AppNoticesModule::class.java, id)
    override val provides: Map<String, ApiVersion> = mapOf(AppNoticesApi.ID to AppNoticesApi.VERSION)
    override val contributions: List<ModuleContribution> = emptyList()
}

package dev.hivens.app.files

import dev.hivens.app.files.api.AppFilesApi
import dev.hivens.app.information.api.AppInformationApi
import dev.hivens.module.ApiVersion
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings

/**
 * The provider of [AppFilesApi] for a desktop, an addition to the application's information: the folder is named after
 * the application. It carries no contribution, since the contract finds [SystemAppFiles] itself.
 */
object AppFilesModule : CompiledModule {
    override val id: String = "nexira.app.files.system"
    override val name: String = "module.app.files"
    override val strings: ModuleStrings = ModuleStrings.resources(AppFilesModule::class.java, id)
    override val provides: Map<String, ApiVersion> = mapOf(AppFilesApi.ID to AppFilesApi.VERSION)
    override val requires: Map<String, ApiVersion> = mapOf(AppInformationApi.ID to AppInformationApi.VERSION)
    override val contributions: List<ModuleContribution> = emptyList()
}

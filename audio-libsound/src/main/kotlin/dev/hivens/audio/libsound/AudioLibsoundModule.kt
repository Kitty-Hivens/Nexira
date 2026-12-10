package dev.hivens.audio.libsound

import dev.hivens.app.information.api.AppInformationApi
import dev.hivens.audio.api.AudioApi
import dev.hivens.module.ApiVersion
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings

/**
 * The provider of [AudioApi] that speaks to the sound server the machine runs.
 *
 * It carries no contribution. Its implementation is registered as a service of the contract's own
 * interface, and the contract finds it there, so a caller names the API and never this module. An
 * assembly that wants the launcher's sound to be the launcher's puts this on the class path, and
 * one that does not pays nothing and has its decoders open their own lines, which is what the
 * contract's empty output means.
 *
 * Replaceable by construction, which is the point of its being a module: another provider for
 * another backend answers the same API id and registers its own implementation, and nothing that
 * plays sound changes.
 */
public object AudioLibsoundModule : CompiledModule {
    override val id: String = "nexira.audio.libsound"
    override val name: String = "module.audio.libsound"
    override val strings: ModuleStrings = ModuleStrings.resources(AudioLibsoundModule::class.java, id)
    override val provides: Map<String, ApiVersion> = mapOf(AudioApi.ID to AudioApi.VERSION)

    // Whose streams these are: the name, the identifier and the icon a volume panel shows them under.
    override val requires: Map<String, ApiVersion> = mapOf(AppInformationApi.ID to AppInformationApi.VERSION)
    override val contributions: List<ModuleContribution> = emptyList()
}

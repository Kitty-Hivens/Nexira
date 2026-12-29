package dev.hivens.audio.android

import dev.hivens.audio.api.AudioApi
import dev.hivens.module.ApiVersion
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings

/** The phone's answer to the audio API. The API finds [AudioTrackOutput] itself, so there is nothing to contribute. */
object AudioAndroidModule : CompiledModule {
    override val id: String = "nexira.audio.android"
    override val name: String = "module.audio.android"
    override val strings: ModuleStrings = ModuleStrings.resources(AudioAndroidModule::class.java, id)
    override val provides: Map<String, ApiVersion> = mapOf(AudioApi.ID to AudioApi.VERSION)
    override val contributions: List<ModuleContribution> = emptyList()
}

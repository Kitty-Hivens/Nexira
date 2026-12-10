package dev.hivens.audio.libsound

import dev.hivens.audio.api.AudioApi
import dev.hivens.audio.api.AudioKeys
import dev.hivens.audio.api.AudioOutput
import dev.hivens.module.ApiVersion
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings
import dev.hivens.scope.KeyContribution
import dev.hivens.scope.ModuleKeys
import dev.hivens.scope.flowSource
import dev.hivens.scope.service
import dev.hivens.services.ScopeLevel
import dev.hivens.services.get
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * The provider of [AudioApi] that speaks to the sound server the machine runs.
 *
 * It brings one key and nothing else: no widgets, no settings, no words of its own beyond its name
 * in a module list. An assembly that wants the launcher's sound to be the launcher's names it, and
 * one that does not pays nothing and has its decoders open their own lines, which is what the
 * contract's null answer means.
 *
 * Replaceable by construction, which is the point of its being a module rather than a class in the
 * host: another provider for another backend answers the same API id, and the resolver binds
 * whoever requires `nexira.audio` to whichever one the build carries.
 */
public object AudioLibsoundModule : CompiledModule {
    override val id: String = "nexira.audio.libsound"
    override val name: String = "module.audio.libsound"
    override val strings: ModuleStrings = ModuleStrings.resources(AudioLibsoundModule::class.java, id)
    override val provides: Map<String, ApiVersion> = mapOf(AudioApi.ID to AudioApi.VERSION)
    override val contributions: List<ModuleContribution> = listOf(AudioKeysContribution)
}

/**
 * The output as a service of this module, answered to every reader through one key.
 *
 * At the application's level, so the connection behind it is the process's: one however many
 * windows are open and however many things decode at once, which is what makes the system mixer
 * show one row for the launcher rather than one per player.
 */
internal object AudioKeysContribution : KeyContribution {
    override val id: String = "audio.libsound.keys"
    override val label: String = "Audio"

    override fun declare(keys: ModuleKeys) {
        keys.service(ScopeLevel.App) { LibsoundOutput() }
        keys.source(AudioKeys.Output) { app ->
            flowSource(MutableStateFlow<AudioOutput>(app.services.get<LibsoundOutput>()))
        }
    }
}

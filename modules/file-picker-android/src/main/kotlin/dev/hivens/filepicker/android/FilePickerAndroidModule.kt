package dev.hivens.filepicker.android

import dev.hivens.filepicker.api.FilePickerApi
import dev.hivens.filepicker.api.FilePickerKeys
import dev.hivens.filepicker.api.answerOn
import dev.hivens.module.ApiVersion
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings
import dev.hivens.scope.KeyContribution
import dev.hivens.scope.ModuleKeys
import dev.hivens.scope.command

/** The phone's own picker. It draws its own title and stands over no window. */
object FilePickerAndroidModule : CompiledModule {
    override val id: String = "nexira.file.picker.android"
    override val name: String = "module.file.picker"
    override val strings: ModuleStrings = ModuleStrings.resources(FilePickerAndroidModule::class.java, id)
    override val provides: Map<String, ApiVersion> = mapOf(FilePickerApi.ID to FilePickerApi.VERSION)
    override val contributions: List<ModuleContribution> = listOf(PickKey)
}

private object PickKey : KeyContribution {
    override val id: String = "file.picker.keys"
    override val label: String = "File picker"

    override fun declare(keys: ModuleKeys) = keys.command(FilePickerKeys.Pick) { window ->
        command { request -> request.answerOn(window.coroutineScope, ::pickWithSystem) }
    }
}

package dev.hivens.filepicker

import dev.hivens.filedialog.api.FileDialogs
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
import dev.hivens.system.api.HostSystemKeys
import dev.hivens.system.api.SystemApi

/** The dialogs of the windowing system, each over the window that asked for it. */
object FilePickerModule : CompiledModule {
    override val id: String = "nexira.file.picker.system"
    override val name: String = "module.file.picker"
    override val strings: ModuleStrings = ModuleStrings.resources(FilePickerModule::class.java, id)
    override val provides: Map<String, ApiVersion> = mapOf(FilePickerApi.ID to FilePickerApi.VERSION)

    // The window a dialog stands over. Without it the dialog is a window of its own and can open behind the launcher.
    override val uses: Map<String, ApiVersion> = mapOf(SystemApi.ID to SystemApi.VERSION)
    override val contributions: List<ModuleContribution> = listOf(PickKey)
}

private object PickKey : KeyContribution {
    override val id: String = "file.picker.keys"
    override val label: String = "File picker"

    override fun declare(keys: ModuleKeys) = keys.command(FilePickerKeys.Pick) { window ->
        val picker = SystemPicker(FileDialogs.found) { window.find(HostSystemKeys.Window)?.state?.value?.handle?.id }
        command { request -> request.answerOn(window.coroutineScope, picker::pick) }
    }
}

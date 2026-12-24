package dev.hivens.ui.widgets.modules

import dev.hivens.app.files.AppFilesModule
import dev.hivens.audio.libsound.AudioLibsoundModule
import dev.hivens.filepicker.FilePickerModule
import dev.hivens.module.api.CompiledModule

/**
 * The desktop's own: libsound has no Android backend yet, so its provider of the audio contract is carried here, and
 * where the files are and which of them the person picks is asked of the system by each kind of system in its own way.
 */
internal actual val PlatformModules: List<CompiledModule> = listOf(AudioLibsoundModule, AppFilesModule, FilePickerModule)

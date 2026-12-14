package dev.hivens.ui.widgets.modules

import dev.hivens.audio.libsound.AudioLibsoundModule
import dev.hivens.module.api.CompiledModule

/** The desktop's own: libsound has no Android backend yet, so its provider of the audio contract is carried here. */
internal actual val PlatformModules: List<CompiledModule> = listOf(AudioLibsoundModule)

package dev.hivens.ui.widgets.modules

import dev.hivens.module.api.CompiledModule

/**
 * None yet. Nothing answers the audio contract here, so it finds its empty output and every decoder plays on the line
 * it opens for itself, which is what a module that uses the contract is written to do.
 */
internal actual val PlatformModules: List<CompiledModule> = emptyList()

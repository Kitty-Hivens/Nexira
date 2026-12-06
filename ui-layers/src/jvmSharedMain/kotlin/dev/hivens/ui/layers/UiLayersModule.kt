package dev.hivens.ui.layers

import dev.hivens.module.ApiVersion
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings

/**
 * The layers as the application carries them: compiled in, and carrying nothing but the library other
 * modules call.
 *
 * It contributes no keys, no widgets and no settings, and it is a module all the same: what it
 * publishes is [UiLayersApi], whose packages a module that names the API is shown and whose code it
 * then calls as ordinary JVM code. The version is the point of saying any of this. The eight names in
 * that API carry behaviour, and before this a jar reached them by nothing at all, so a change to them
 * broke whatever was built on the old one with nothing in a manifest to have asked.
 *
 * Nothing is brought in by it and nothing waits for it: a document that names no layers still draws,
 * because a modal [Layer] with no [LayerHost] above it falls back to a Compose popup over the window.
 */
object UiLayersModule : CompiledModule {
    override val id: String = UiLayersApi.ID

    override val name: String = "ui.layers.name"

    override val strings: ModuleStrings = ModuleStrings.resources(UiLayersModule::class.java, UiLayersApi.ID)

    override val provides: Map<String, ApiVersion> = mapOf(UiLayersApi.ID to UiLayersApi.VERSION)

    // The API's own object lives in this module's package, so the package is read off it: what it
    // publishes is itself, which is what a library module publishes.
    override val apiPackages: Map<String, Set<String>> =
        mapOf(UiLayersApi.ID to setOf(UiLayersApi::class.java.name.substringBeforeLast('.')))

    override val contributions: List<ModuleContribution> = emptyList()
}

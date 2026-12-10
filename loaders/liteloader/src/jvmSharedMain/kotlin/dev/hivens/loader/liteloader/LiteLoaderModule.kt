package dev.hivens.loader.liteloader

import dev.hivens.launch.api.LaunchApi
import dev.hivens.launch.api.loader.LoaderContribution
import dev.hivens.launch.api.loader.LoaderResolver
import dev.hivens.launch.api.loader.LoaderSetup
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings
import dev.hivens.module.ApiVersion
import dev.hivens.services.LevelServices

/**
 * LiteLoader as the application carries it: compiled in, and brought in by a document that names [ID] like any jar
 * would be. A document that does not name it has no LiteLoader, and a pack asking for one is refused by name.
 *
 * It brings one loader and nothing else: no widget, no key, no screen.
 */
object LiteLoaderModule : CompiledModule {
    const val ID: String = "nexira.loader.liteloader"

    override val id: String = ID
    override val name: String = "loader.liteloader.name"
    override val strings: ModuleStrings = ModuleStrings.resources(LiteLoaderModule::class.java, ID)

    /** The loader contract it answers, without which there is nothing for it to be brought in for. */
    override val requires: Map<String, ApiVersion> = mapOf(LaunchApi.ID to LaunchApi.VERSION)

    override val contributions: List<ModuleContribution> = listOf(LiteLoaderLoader)
}

/**
 * LiteLoader, the launchwrapper tweaker for Minecraft 1.5 to 1.12.2, run on its own. Beside Forge it needs nothing
 * from here: FML loads a jar in `mods/` whose manifest names a tweak class, which LiteLoader's does, so a Forge
 * pack carries it as a mod instead.
 */
internal object LiteLoaderLoader : LoaderContribution {
    override val id: String = "liteloader"
    override val label: String = "LiteLoader"
    override val loader: String = "liteloader"

    override fun open(services: LevelServices, setup: LoaderSetup): LoaderResolver = LiteLoaderResolver(setup)
}

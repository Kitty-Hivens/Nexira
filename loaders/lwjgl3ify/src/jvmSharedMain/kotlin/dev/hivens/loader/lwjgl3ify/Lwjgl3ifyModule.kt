package dev.hivens.loader.lwjgl3ify

import dev.hivens.launch.api.LaunchApi
import dev.hivens.launch.api.loader.LoaderContribution
import dev.hivens.launch.api.loader.LoaderMods
import dev.hivens.launch.api.loader.LoaderResolver
import dev.hivens.launch.api.loader.LoaderSetup
import dev.hivens.loader.kit.ForgeFamily
import dev.hivens.module.ApiVersion
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings
import dev.hivens.services.LevelServices

/**
 * lwjgl3ify as the application carries it: compiled in. A build without it has no lwjgl3ify, and a pack asking for one is refused by name.
 */
object Lwjgl3ifyModule : CompiledModule {
    const val ID: String = "nexira.loader.lwjgl3ify"

    override val id: String = ID
    override val name: String = "loader.lwjgl3ify.name"
    override val strings: ModuleStrings = ModuleStrings.resources(Lwjgl3ifyModule::class.java, ID)

    /** The loader contract it answers, without which there is nothing for it to be brought in for. */
    override val requires: Map<String, ApiVersion> = mapOf(LaunchApi.ID to LaunchApi.VERSION)

    override val contributions: List<ModuleContribution> = listOf(Lwjgl3ifyLoader)
}

/** lwjgl3ify, which modernises Minecraft 1.7.10 onto LWJGL3 and a current Java. */
internal object Lwjgl3ifyLoader : LoaderContribution {
    override val id: String = "lwjgl3ify"
    override val label: String = "lwjgl3ify"
    override val loader: String = "lwjgl3ify"
    override val rank: Int = 70

    override fun serves(mcVersion: String): Boolean = mcVersion == Lwjgl3ifyResolver.LWJGL3IFY_MINECRAFT

    /** As with Cleanroom: no index to ask for a latest, so a pack names the build it wants. */
    override val needsVersion: Boolean = true

    /** It runs on FML, so it runs Forge's mods and reads their manifests. No catalogue lists a mod for it by name. */
    override fun mods(mcVersion: String): LoaderMods = ForgeFamily.launchwrapperMods()

    override fun movesToLwjgl3(mcVersion: String): Boolean = serves(mcVersion)

    override fun open(services: LevelServices, setup: LoaderSetup): LoaderResolver = Lwjgl3ifyResolver(setup)
}

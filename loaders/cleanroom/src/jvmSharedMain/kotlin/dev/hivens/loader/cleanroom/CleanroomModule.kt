package dev.hivens.loader.cleanroom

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
 * Cleanroom as the application carries it: compiled in. A build without it has no Cleanroom, and a pack asking for one is refused by name.
 */
object CleanroomModule : CompiledModule {
    const val ID: String = "nexira.loader.cleanroom"

    override val id: String = ID
    override val name: String = "loader.cleanroom.name"
    override val strings: ModuleStrings = ModuleStrings.resources(CleanroomModule::class.java, ID)

    /** The loader contract it answers, without which there is nothing for it to be brought in for. */
    override val requires: Map<String, ApiVersion> = mapOf(LaunchApi.ID to LaunchApi.VERSION)

    override val contributions: List<ModuleContribution> = listOf(CleanroomLoader)
}

/** Cleanroom, which modernises Minecraft 1.12.2 onto LWJGL3 and a current Java. */
internal object CleanroomLoader : LoaderContribution {
    override val id: String = "cleanroom"
    override val label: String = "Cleanroom"
    override val loader: String = "cleanroom"
    override val rank: Int = 60

    override fun serves(mcVersion: String): Boolean = mcVersion == CleanroomResolver.CLEANROOM_MINECRAFT

    /** Its builds are on its release page, which a launch does not read, so a pack names the one it wants. */
    override val needsVersion: Boolean = true

    /** It runs on FML, so it runs Forge's mods and reads their manifests. No catalogue lists a mod for it by name. */
    override fun mods(mcVersion: String): LoaderMods = ForgeFamily.launchwrapperMods()

    override fun movesToLwjgl3(mcVersion: String): Boolean = serves(mcVersion)

    override fun open(services: LevelServices, setup: LoaderSetup): LoaderResolver = CleanroomResolver(setup)
}

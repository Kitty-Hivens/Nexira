package dev.hivens.loader.forge

import dev.hivens.launch.api.LaunchApi
import dev.hivens.launch.api.loader.LoaderContribution
import dev.hivens.launch.api.loader.LoaderResolver
import dev.hivens.launch.api.loader.LoaderSetup
import dev.hivens.module.ApiVersion
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings
import dev.hivens.services.LevelServices

/**
 * Forge and NeoForge as the application carries them: compiled in. A build without it has neither, and a pack asking for one is refused by
 * name.
 *
 * Three loaders, one module. Forge is two: up to Minecraft 1.12.2 it launches through launchwrapper and needs no
 * install step, and from 1.13 its own processors patch the client jar through the official installer. A manifest
 * says only `forge`, so the two eras are two contributions under that one name, each saying which Minecraft
 * versions are its own. NeoForge is installed the way modern Forge is and shares that machinery, which is why it
 * is here rather than in a module of its own.
 */
object ForgeModule : CompiledModule {
    const val ID: String = "nexira.loader.forge"

    override val id: String = ID
    override val name: String = "loader.forge.name"
    override val strings: ModuleStrings = ModuleStrings.resources(ForgeModule::class.java, ID)

    /** The loader contract it answers, without which there is nothing for it to be brought in for. */
    override val requires: Map<String, ApiVersion> = mapOf(LaunchApi.ID to LaunchApi.VERSION)

    override val contributions: List<ModuleContribution> = listOf(ForgeLegacyLoader, ForgeModernLoader, NeoForgeLoader)
}

/**
 * Forge up to 1.12.2, which launches through launchwrapper and needs no install processors at all: the official
 * vanilla client plus the forge libraries is the whole runtime.
 */
internal object ForgeLegacyLoader : LoaderContribution {
    override val id: String = "forge-legacy"
    override val label: String = "Forge"
    override val loader: String = "forge"
    override val rank: Int = 10

    override fun serves(mcVersion: String): Boolean = launchwrapperEra(mcVersion)

    override fun open(services: LevelServices, setup: LoaderSetup): LoaderResolver = ForgeLegacyResolver(setup)
}

/** Forge from 1.13, which patches the client through its official installer. */
internal object ForgeModernLoader : LoaderContribution {
    override val id: String = "forge"
    override val label: String = "Forge"
    override val loader: String = "forge"
    override val rank: Int = 10

    override fun serves(mcVersion: String): Boolean = !launchwrapperEra(mcVersion)

    override fun open(services: LevelServices, setup: LoaderSetup): LoaderResolver = ModernInstallerResolver.forge(setup)
}

/** NeoForge, which patches the client through its official installer for every version it has. */
internal object NeoForgeLoader : LoaderContribution {
    override val id: String = "neoforge"
    override val label: String = "NeoForge"
    override val loader: String = "neoforge"
    override val rank: Int = 20

    override fun open(services: LevelServices, setup: LoaderSetup): LoaderResolver = ModernInstallerResolver.neoforge(setup)
}

/** Forge that launches through launchwrapper, which is Minecraft 1.12.2 and earlier. */
internal fun launchwrapperEra(mcVersion: String): Boolean {
    val parts = mcVersion.split('.')
    val major = parts.getOrNull(0)?.toIntOrNull() ?: return false
    val minor = parts.getOrNull(1)?.toIntOrNull() ?: return false
    return major == 1 && minor <= 12
}

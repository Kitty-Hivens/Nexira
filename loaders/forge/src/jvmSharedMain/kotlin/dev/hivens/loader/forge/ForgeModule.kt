package dev.hivens.loader.forge

import dev.hivens.launch.api.LaunchApi
import dev.hivens.launch.api.loader.LoaderContribution
import dev.hivens.launch.api.loader.LoaderLook
import dev.hivens.launch.api.loader.LoaderMods
import dev.hivens.launch.api.loader.LoaderResolver
import dev.hivens.launch.api.loader.LoaderSetup
import dev.hivens.launch.api.loader.ScreenSwitch
import dev.hivens.loader.kit.ForgeFamily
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
    override val look: LoaderLook get() = FORGE_LOOK

    override fun serves(mcVersion: String): Boolean = mcVersion in VERSIONS

    override fun mods(mcVersion: String): LoaderMods = ForgeFamily.launchwrapperMods()

    override fun open(services: LevelServices, setup: LoaderSetup): LoaderResolver = ForgeLegacyResolver(setup)

    /**
     * The versions it can be started on. Those between were passed over. Up to 1.5.1 it has no installer and was unpacked
     * into the client jar by hand, and the one for 1.5.2 fetches a file at its first start that is no longer published.
     */
    private val VERSIONS = setOf(
        "1.6.1", "1.6.2", "1.6.4", "1.7.2", "1.7.10", "1.8", "1.8.8", "1.8.9", "1.9", "1.9.4",
        "1.10", "1.10.2", "1.11", "1.11.2", "1.12", "1.12.1", "1.12.2",
    )
}

/** Forge from 1.13, which patches the client through its official installer. */
internal object ForgeModernLoader : LoaderContribution {
    override val id: String = "forge"
    override val label: String = "Forge"
    override val loader: String = "forge"
    override val rank: Int = 10
    override val look: LoaderLook get() = FORGE_LOOK

    override fun serves(mcVersion: String): Boolean = !launchwrapperEra(mcVersion)

    /** From 1.17 to 1.19 it drew its progress inside the window of the game, so there is nothing to hand off and nothing to switch. */
    override fun loadingScreen(mcVersion: String): ScreenSwitch? = when {
        atLeast(mcVersion, minor = 20) -> EARLY_WINDOW
        atLeast(mcVersion, minor = 13) && !atLeast(mcVersion, minor = 17) -> EARLY_PROGRESS
        else -> null
    }

    override fun open(services: LevelServices, setup: LoaderSetup): LoaderResolver = ModernInstallerResolver.forge(setup)

    override fun mods(mcVersion: String): LoaderMods =
        LoaderMods(builds = listOf("forge"), manifests = listOf("forge"), satisfies = ForgeFamily.IDS)
}

/** NeoForge, which patches the client through its official installer for every version it has. */
internal object NeoForgeLoader : LoaderContribution {
    override val id: String = "neoforge"
    override val label: String = "NeoForge"
    override val loader: String = "neoforge"
    override val rank: Int = 20
    override val look: LoaderLook get() = NEOFORGE_LOOK

    /**
     * It took a manifest of its own with 1.20.5 and reads no `mods.toml` from then on, so the needs of a jar's Forge half
     * are not the pack's there. 1.20.1 is where it was forked, and there alone it runs Forge's mods. It ships MixinExtras.
     */
    override fun mods(mcVersion: String): LoaderMods = LoaderMods(
        builds = if (mcVersion.trim() == "1.20.1") listOf("neoforge", "forge") else listOf("neoforge"),
        manifests = if (atLeast(mcVersion, minor = 20, patch = 5)) listOf("neoforge") else listOf("neoforge", "forge"),
        satisfies = ForgeFamily.IDS + setOf("neoforge", "mixinextras"),
    )

    override fun loadingScreen(mcVersion: String): ScreenSwitch = EARLY_WINDOW

    override fun open(services: LevelServices, setup: LoaderSetup): LoaderResolver = ModernInstallerResolver.neoforge(setup)
}

/** Whether [mcVersion] is 1.[minor].[patch] or newer. Minecraft numbered itself 1.x until 26.1. One that does not read is not. */
internal fun atLeast(mcVersion: String, minor: Int, patch: Int = 0): Boolean {
    val parts = mcVersion.trim().split('.', '-').map { it.toIntOrNull() }
    val major = parts.getOrNull(0) ?: return false
    if (major != 1) return major > 1
    val second = parts.getOrNull(1) ?: return false
    return second > minor || (second == minor && (parts.getOrNull(2) ?: 0) >= patch)
}

/** Forge that launches through launchwrapper, which is Minecraft 1.12.2 and earlier. */
internal fun launchwrapperEra(mcVersion: String): Boolean {
    val parts = mcVersion.split('.')
    val major = parts.getOrNull(0)?.toIntOrNull() ?: return false
    val minor = parts.getOrNull(1)?.toIntOrNull() ?: return false
    return major == 1 && minor <= 12
}

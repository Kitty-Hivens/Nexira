package dev.hivens.launch.runtime.loader

import dev.hivens.launch.api.loader.LoaderContribution
import dev.hivens.launch.api.loader.LoaderResolver
import dev.hivens.launch.api.loader.LoaderSetup
import dev.hivens.services.LevelServices

/**
 * The mod loaders the launch brings itself, as contributions like any module's.
 *
 * Each is one loader by the name a pack's record spells, and each is opened with nothing but what the launch
 * offers every loader alike: the channel it reads its upstream on, the folder it keeps what it read in, and the
 * runner that starts an official installer where this device can start one. A loader of its own module is
 * brought in exactly this way, which is what these being ordinary contributions is for.
 *
 * Their ids are what each keeps its files under, so they are the names the loader cache already has.
 */
internal val LaunchLoaders: List<LoaderContribution> = listOf(
    ForgeLegacyLoader,
    ForgeModernLoader,
    NeoForgeLoader,
    FabricLoader,
    QuiltLoader,
    LegacyFabricLoader,
    CleanroomLoader,
    Lwjgl3ifyLoader,
    LiteLoaderLoader,
)

/**
 * Forge up to 1.12.2, which launches through launchwrapper and needs no install processors at all: the vanilla
 * client plus the forge libraries is the whole runtime.
 */
internal object ForgeLegacyLoader : LoaderContribution {
    override val id: String = "forge-legacy"
    override val label: String = "Forge"
    override val loader: String = "forge"

    override fun serves(mcVersion: String): Boolean = launchwrapperEra(mcVersion)

    override fun open(services: LevelServices, setup: LoaderSetup): LoaderResolver = ForgeLegacyResolver(setup)
}

/** Forge from 1.13, which patches the client through its official installer. */
internal object ForgeModernLoader : LoaderContribution {
    override val id: String = "forge"
    override val label: String = "Forge"
    override val loader: String = "forge"

    override fun serves(mcVersion: String): Boolean = !launchwrapperEra(mcVersion)

    override fun open(services: LevelServices, setup: LoaderSetup): LoaderResolver = ModernInstallerResolver.forge(setup)
}

/** NeoForge, which patches the client through its official installer for every version it has. */
internal object NeoForgeLoader : LoaderContribution {
    override val id: String = "neoforge"
    override val label: String = "NeoForge"
    override val loader: String = "neoforge"

    override fun open(services: LevelServices, setup: LoaderSetup): LoaderResolver = ModernInstallerResolver.neoforge(setup)
}

internal object FabricLoader : LoaderContribution {
    override val id: String = "fabric"
    override val label: String = "Fabric"
    override val loader: String = "fabric"

    override fun open(services: LevelServices, setup: LoaderSetup): LoaderResolver =
        FabricLikeResolver(setup, loaderId = loader, metaBaseUrl = FabricLikeResolver.FABRIC_META)
}

internal object QuiltLoader : LoaderContribution {
    override val id: String = "quilt"
    override val label: String = "Quilt"
    override val loader: String = "quilt"

    override fun open(services: LevelServices, setup: LoaderSetup): LoaderResolver =
        FabricLikeResolver(setup, loaderId = loader, metaBaseUrl = FabricLikeResolver.QUILT_META)
}

internal object LegacyFabricLoader : LoaderContribution {
    override val id: String = "legacy-fabric"
    override val label: String = "Legacy Fabric"
    override val loader: String = "legacy-fabric"

    override fun open(services: LevelServices, setup: LoaderSetup): LoaderResolver =
        FabricLikeResolver(setup, loaderId = loader, metaBaseUrl = FabricLikeResolver.LEGACY_FABRIC_META)
}

/** Cleanroom, which modernises Minecraft 1.12.2 onto LWJGL3 and a current Java. */
internal object CleanroomLoader : LoaderContribution {
    override val id: String = "cleanroom"
    override val label: String = "Cleanroom"
    override val loader: String = "cleanroom"

    /** Its builds are on its release page, which a launch does not read, so a pack names the one it wants. */
    override val needsVersion: Boolean = true

    override fun open(services: LevelServices, setup: LoaderSetup): LoaderResolver = CleanroomResolver(setup)
}

/** lwjgl3ify, which modernises Minecraft 1.7.10 onto LWJGL3 and a current Java. */
internal object Lwjgl3ifyLoader : LoaderContribution {
    override val id: String = "lwjgl3ify"
    override val label: String = "lwjgl3ify"
    override val loader: String = "lwjgl3ify"

    /** As with Cleanroom: no index to ask for a latest. */
    override val needsVersion: Boolean = true

    override fun open(services: LevelServices, setup: LoaderSetup): LoaderResolver = Lwjgl3ifyResolver(setup)
}

internal object LiteLoaderLoader : LoaderContribution {
    override val id: String = "liteloader"
    override val label: String = "LiteLoader"
    override val loader: String = "liteloader"

    override fun open(services: LevelServices, setup: LoaderSetup): LoaderResolver = LiteLoaderResolver(setup)
}

/** Forge that launches through launchwrapper, which is Minecraft 1.12.2 and earlier. */
internal fun launchwrapperEra(mcVersion: String): Boolean {
    val parts = mcVersion.split('.')
    val major = parts.getOrNull(0)?.toIntOrNull() ?: return false
    val minor = parts.getOrNull(1)?.toIntOrNull() ?: return false
    return major == 1 && minor <= 12
}

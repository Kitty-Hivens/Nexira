package dev.hivens.loader.fabric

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
 * Fabric, Quilt and Legacy Fabric as the application carries them: compiled in, and brought in by a document that
 * names [ID] like any jar would be. A document that does not name it has none of the three, and a pack asking for
 * one is refused by name.
 *
 * The three are one module because they are one resolver: each answers a meta service with a ready launch profile,
 * and only the service's URL and the name a record spells differ.
 */
object FabricModule : CompiledModule {
    const val ID: String = "nexira.loader.fabric"

    override val id: String = ID
    override val name: String = "loader.fabric.name"
    override val strings: ModuleStrings = ModuleStrings.resources(FabricModule::class.java, ID)

    /** The loader contract it answers, without which there is nothing for it to be brought in for. */
    override val requires: Map<String, ApiVersion> = mapOf(LaunchApi.ID to LaunchApi.VERSION)

    override val contributions: List<ModuleContribution> = listOf(FabricLoader, QuiltLoader, LegacyFabricLoader)
}

/** One of the three, by the name a pack's record spells and the meta service that answers for it. */
internal abstract class FabricLike(
    override val id: String,
    override val label: String,
    private val metaBaseUrl: String,
) : LoaderContribution {
    override val loader: String get() = id

    override fun open(services: LevelServices, setup: LoaderSetup): LoaderResolver =
        FabricLikeResolver(setup, loaderId = loader, metaBaseUrl = metaBaseUrl)
}

internal object FabricLoader : FabricLike("fabric", "Fabric", FabricLikeResolver.FABRIC_META)

internal object QuiltLoader : FabricLike("quilt", "Quilt", FabricLikeResolver.QUILT_META)

internal object LegacyFabricLoader : FabricLike("legacy-fabric", "Legacy Fabric", FabricLikeResolver.LEGACY_FABRIC_META)

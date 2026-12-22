package dev.hivens.source.mirror

import dev.hivens.packs.api.PacksApi
import dev.hivens.catalogue.api.CatalogueApi
import dev.hivens.catalogue.api.PackListing
import dev.hivens.catalogue.api.PackSourceContribution
import dev.hivens.catalogue.api.SourceFilter
import dev.hivens.catalogue.api.SourceFilterOption
import dev.hivens.catalogue.api.SourceIcon
import dev.hivens.core.api.interfaces.ISettingsService
import dev.hivens.core.api.interfaces.ReadingLanguage
import dev.hivens.launcher.PackInstaller
import dev.hivens.launcher.smrt.SmrtPackClient
import dev.hivens.launcher.sources.EngineSources
import dev.hivens.launcher.sources.SourcePackWork
import dev.hivens.launcher.update.PackUpdateService
import dev.hivens.module.api.CompiledModule
import dev.hivens.scope.KeyContribution
import dev.hivens.services.LevelServices
import dev.hivens.module.api.ModuleContribution
import dev.hivens.scope.ModuleKeys
import dev.hivens.module.api.ModuleStrings
import dev.hivens.services.find
import dev.hivens.services.get
import dev.hivens.scope.service
import dev.hivens.module.ApiVersion
import dev.hivens.services.ScopeLevel

/**
 * The Hivens mirror as a source of the catalogue, as the application carries it:
 * compiled in, and brought in by a document that names [ID] like any jar would be.
 */
object MirrorSourceModule : CompiledModule {
    const val ID: String = "nexira.source.mirror"

    override val id: String = ID
    override val name: String = NAME
    override val strings: ModuleStrings = ModuleStrings.resources(MirrorSourceModule::class.java, ID)
    override val requires: Map<String, ApiVersion> = mapOf(CatalogueApi.ID to CatalogueApi.VERSION)

    // The record every operation on one of its packs takes, which the packs API publishes.
    override val uses: Map<String, ApiVersion> = mapOf(PacksApi.ID to PacksApi.VERSION)
    override val contributions: List<ModuleContribution> = listOf(MirrorSourceKeys, MirrorPackSource)

    private const val NAME = "mirror.name"
}

/** The mirror's listing, answering as well for what the mirror does to its packs. */
class MirrorPacks(val listing: MirrorListing, work: SourcePackWork) : PackListing by listing, SourcePackWork by work

/**
 * Makes what answers for the mirror, once for the app, over the engine's mirror client,
 * its installer and its updater, which the host offers every module alike. [MirrorPackSource] hands the
 * catalogue that, and the engine its work.
 */
object MirrorSourceKeys : KeyContribution {
    override val id: String = "mirror.source"
    override val label: String = "Hivens mirror"

    override fun declare(keys: ModuleKeys) {
        keys.service(ScopeLevel.App) { context ->
            val host = context.services
            val settings = host.get<ISettingsService>()
            val reading = host.find<ReadingLanguage>()
            val client = host.get<SmrtPackClient>()
            MirrorPacks(
                MirrorListing(client, languages = { reading?.tags() ?: listOf(settings.getSettings().locale) }),
                MirrorPackWork(client, host.get<PackInstaller>(), host.get<PackUpdateService>()),
            )
        }
    }
}

/**
 * The mirror's listing as a pack source. It answers with its whole listing whatever page
 * is asked, so it does not page, and it splits its list by who built a pack: the mirror
 * itself or a member of its community. It installs, updates, reattaches and repairs its
 * packs.
 */
object MirrorPackSource : PackSourceContribution {
    /** The id every mirror pack record carries. */
    val ID: String = EngineSources.Mirror.id

    /** The filter a card names under [CatalogueCard.facets][dev.hivens.catalogue.api.CatalogueCard.facets], and its two options. */
    const val BUILT_BY: String = "builtBy"
    const val OWN: String = "own"
    const val COMMUNITY: String = "community"

    const val LABEL: String = "source.name"
    const val PLACE: String = "source.place"
    const val BUILT_BY_LABEL: String = "filter.builtBy"
    const val COMMUNITY_LABEL: String = "filter.builtBy.community"

    override val id: String = ID
    override val label: String = LABEL
    override val place: String = PLACE
    override val icon: SourceIcon = SourceIcon.Named("storage")
    override val paged: Boolean = false
    override val filters: List<SourceFilter> = listOf(
        SourceFilter(
            id = BUILT_BY,
            label = BUILT_BY_LABEL,
            options = listOf(
                // The mirror's own packs go by the mirror's name.
                SourceFilterOption(OWN, LABEL, SourceIcon.Named("verified")),
                SourceFilterOption(COMMUNITY, COMMUNITY_LABEL, SourceIcon.Named("groups")),
            ),
        ),
    )

    override fun open(services: LevelServices): PackListing = services.get<MirrorPacks>()
}

package dev.hivens.source.mirror

import dev.hivens.catalogue.api.CatalogueCard
import dev.hivens.catalogue.api.GalleryItem
import dev.hivens.catalogue.api.PackDetails
import dev.hivens.catalogue.api.PackListing
import dev.hivens.catalogue.api.ProjectBuild
import dev.hivens.catalogue.api.ProjectCreator
import dev.hivens.core.api.dto.smrt.SmrtCommunityPack
import dev.hivens.core.api.dto.smrt.SmrtManifestVersions
import dev.hivens.core.api.dto.smrt.SmrtPackListing
import dev.hivens.core.api.dto.smrt.SmrtPackManifest
import dev.hivens.core.api.dto.smrt.SmrtPackSummary
import dev.hivens.core.api.dto.smrt.inLanguage
import dev.hivens.core.api.dto.smrt.toDomain
import dev.hivens.catalogue.api.VersionChannel
import dev.hivens.launcher.smrt.SmrtPackClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import org.slf4j.LoggerFactory
import kotlin.time.Duration.Companion.milliseconds

/**
 * What the Hivens mirror answers as a source: its listing, a pack's page and its
 * builds. The mirror has no query endpoint, so [search] lists everything and filters
 * client-side.
 *
 * Its own packs and its community's are two listings, and one list here: the
 * official ones first, in the mirror's order, then the community's, each with the
 * owner's login. Ranked no other way, because ranking packs by what players do
 * would need the mirror to be told what they do. The community listing is the
 * smaller half of the answer, so a failure there leaves the official packs on
 * screen rather than taking them down with it. [details]
 * carries the full retained build list so the Browse install picker can offer
 * any version (the installer takes the picked build's own manifest), and
 * degrades to the single latest when the listing is unavailable.
 *
 * Not wrapped in a search cache: a search is a filter over the listing, which
 * [SmrtPackClient] already keeps on disk, and a second cache over it took the inner
 * one's stale answer as a fresh one of its own.
 *
 * The mirror carries its text per language beside the untagged copy. It is
 * picked here, where the wire shape becomes the catalogue's, by [languages]: the
 * reader's tags, best first, asked on every read so a change of interface language reaches
 * the next answer. The catalogue's values keep one string per field, and no
 * screen that draws them has to know there were several.
 *
 * Each card says whose it is under [MirrorPackSource.BUILT_BY]: the mirror's own or
 * its community's.
 */
class MirrorListing(
    private val client: SmrtPackClient,
    private val pollIntervalMs: Long = POLL_INTERVAL_MS,
    private val languages: () -> List<String> = { emptyList() },
) : PackListing {
    private val log = LoggerFactory.getLogger(MirrorListing::class.java)

    private val origin: String = MirrorPackSource.ID

    override suspend fun search(query: String, page: Int): List<CatalogueCard> =
        matching(client.listPacks(), communityOrNone(forceRefresh = false), query)

    /**
     * The stored listing at once, then the mirror asked again every
     * [pollIntervalMs] for as long as the screen collects, and a new list only
     * when the answer differs.
     *
     * The listing is the one call nothing else refreshes: a pack published on the
     * mirror stayed out of Browse until the stored copy expired, and a restart
     * did not help, because the copy is on disk. A failed refresh or poll keeps
     * what is shown and asks again on the next one. Only a failure before anything
     * was shown ends the stream, since then there is nothing to keep.
     */
    override fun searchStream(query: String, page: Int): Flow<List<CatalogueCard>> = flow {
        var last: List<CatalogueCard>? = null
        var community: List<SmrtCommunityPack> = emptyList()
        // The stored listing is handed over before the refresh behind it is asked,
        // so that refresh can fail with a list already on screen. Thrown on from
        // there, it ended the stream before the first poll and the list stayed the
        // stored one for the whole visit. Only a failure with nothing shown yet
        // ends the stream, which the screen then reports with its retry.
        try {
            // The community half joins when it arrives and never holds the official
            // half back: it starts empty, and a failure keeps what it had.
            val communityView = client.communityStream()
                .onStart { emit(emptyList()) }
                .catch { log.debug("mirror community listing unavailable", it) }
            client.packsStream().combine(communityView) { listing, members -> listing to members }.collect { (listing, members) ->
                community = members
                val packs = matching(listing, members, query)
                if (packs != last) {
                    last = packs
                    emit(packs)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (last == null) throw e
            log.debug("mirror listing refresh failed, keeping the stored list and polling", e)
        }
        while (true) {
            delay(pollIntervalMs.milliseconds)
            val listing = try {
                client.listPacks(forceRefresh = true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log.debug("mirror listing poll failed, keeping the shown list", e)
                continue
            }
            community = communityOrNone(forceRefresh = true) ?: community
            val packs = matching(listing, community, query)
            if (packs != last) {
                log.info("mirror listing changed: {} pack(s) for \"{}\"", packs.size, query)
                last = packs
                emit(packs)
            }
        }
    }

    /** The community listing, or null when it could not be read. */
    private suspend fun communityOrNone(forceRefresh: Boolean): List<SmrtCommunityPack>? = try {
        client.listCommunity(forceRefresh)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        log.debug("mirror community listing unavailable", e)
        null
    }

    private fun matching(listing: SmrtPackListing, community: List<SmrtCommunityPack>?, query: String): List<CatalogueCard> {
        val tags = languages()
        val official = listing.packs.map { it to null }
        // A pack listed in both is the mirror's own: a promotion moves it across.
        val ownIds = listing.packs.mapTo(HashSet()) { it.packId }
        val members = community.orEmpty().filter { it.summary.packId !in ownIds }.map { it.summary to it.ownerLogin }
        return (official + members)
            .map { (s, owner) -> Triple(s, owner, taglineOf(s, tags)) }
            .filter { (s, _, tagline) ->
                query.isBlank() ||
                    s.displayName.contains(query, ignoreCase = true) ||
                    tagline.contains(query, ignoreCase = true)
            }
            .map { (s, owner, tagline) ->
                CatalogueCard(
                    origin = origin,
                    id = s.packId,
                    title = s.displayName,
                    tagline = tagline,
                    iconUrl = s.iconUrl,
                    bannerUrl = s.bannerUrl,
                    tags = s.tags,
                    mcVersion = s.minecraftVersion,
                    community = owner != null,
                    author = owner,
                    facets = mapOf(MirrorPackSource.BUILT_BY to if (owner != null) MirrorPackSource.COMMUNITY else MirrorPackSource.OWN),
                )
            }
    }

    private fun taglineOf(s: SmrtPackSummary, tags: List<String>): String = inLanguage(s.tagline, s.taglineI18n, tags) ?: s.tagline

    override suspend fun details(packId: String): PackDetails = coroutineScope {
        // Summary + manifest + build listing in parallel: the manifest carries
        // loader, Java and the sign-in the pack needs, the listing feeds the
        // versions (server order, newest first) and names the latest build.
        val summaryD = async { client.fetchSummary(packId) }
        val manifestD = async { client.fetchManifest(packId) }
        val listingD = async { runCatching { client.listBuilds(packId) }.getOrNull() }
        detailsOf(summaryD.await(), manifestD.await(), listingD.await())
    }

    /**
     * The three reads as streams, each the stored copy and then the mirror's answer,
     * and the page again whenever one of them moves. A refresh that fails keeps what
     * that read already gave. Only the summary or the manifest failing with nothing
     * stored ends the stream, since then there is no page. The build listing is the
     * optional third, as it is for [details].
     */
    override fun detailsStream(packId: String): Flow<PackDetails> = combine(
        client.summaryStream(packId).keepingLast("summary", packId),
        client.manifestStream(packId).keepingLast("manifest", packId),
        client.buildsStream(packId).optional(packId),
    ) { s, m, listing -> detailsOf(s, m, listing) }
        .distinctUntilChanged()

    /** The last value survives a failure behind it, and only a failure before any value is thrown on. */
    private fun <T> Flow<T>.keepingLast(what: String, packId: String): Flow<T> = flow {
        var seen = false
        emitAll(
            onEach { seen = true }.catch { e ->
                if (!seen) throw e
                log.debug("mirror {} refresh for {} failed, keeping the stored one", what, packId, e)
            },
        )
    }

    /** A read the page does without: null in place of nothing, and the last value kept on a later failure. */
    private fun <T : Any> Flow<T>.optional(packId: String): Flow<T?> = flow {
        var seen = false
        emitAll(
            map<T, T?> { it }.onEach { seen = true }.catch { e ->
                log.debug("mirror build listing for {} unavailable", packId, e)
                if (!seen) emit(null)
            },
        )
    }

    private suspend fun detailsOf(s: SmrtPackSummary, m: SmrtPackManifest, listing: SmrtManifestVersions?): PackDetails {
        // The summary names a community pack's owner by account id only. The
        // login is the community listing's, read from its stored copy as a rule.
        val owner = if (s.tier == COMMUNITY_TIER) {
            communityOrNone(forceRefresh = false)?.firstOrNull { it.summary.packId == s.packId }?.ownerLogin
        } else {
            null
        }
        val tags = languages()
        val versions = listing?.builds.orEmpty()
            .map { it.forLanguage(tags) }
            .map { b ->
                ProjectBuild(
                    id = b.versionNumber,
                    name = b.versionNumber,
                    versionNumber = b.versionNumber,
                    versionType = b.channel.wire,
                    // A build that names its own runtime is read for it, so a pack
                    // that moved loader or game version says which build did.
                    gameVersions = listOf(b.minecraftVersion ?: m.minecraft.version),
                    loaders = listOf(b.loaderName ?: m.loader.name),
                    datePublished = b.datePublished.orEmpty(),
                    changelog = b.changelog,
                    modsCount = b.modsCount,
                    sizeBytes = b.sizeBytes,
                )
            }
            .ifEmpty { listOf(versionOf(s, m)) }
        return PackDetails(
            origin = origin,
            id = s.packId,
            title = s.displayName,
            tagline = taglineOf(s, tags),
            iconUrl = s.iconUrl,
            bannerUrl = s.bannerUrl,
            // The mirror publishes URLs and no captions, so one size serves both
            // the grid and the lightbox and the shots go uncaptioned.
            gallery = galleryOf(s),
            bodyMarkdown = inLanguage(s.descriptionMd, s.descriptionMdI18n, tags),
            tags = s.tags,
            runtimeLabel = "Java ${m.java.major}",
            versions = versions,
            gameVersions = versions.flatMap { it.gameVersions }.distinct(),
            loaders = versions.flatMap { it.loaders }.distinct(),
            updatedAt = s.latestBuiltAt,
            // The pointer the mirror serves as current, which a curator may have
            // left on a beta. The listing's newest is not necessarily it.
            latestVersionId = listing?.latest ?: s.latestPackVersion,
            signIn = listOfNotNull(m.auth?.toDomain()?.provider),
            // No avatar: the only picture of a member is their GitHub one, and the
            // page asking GitHub for it would tell GitHub who looked at the pack.
            creators = owner?.let { listOf(ProjectCreator(name = it, role = OWNER_ROLE, owner = true)) }.orEmpty(),
        )
    }

    /**
     * The pack's shots, its banner first where it is kept apart from them: a picture a
     * curator chose to lead with belongs at the head of the gallery. The mirror
     * publishes URLs and no captions, so one size serves both the grid and the
     * lightbox and the shots go uncaptioned.
     */
    private fun galleryOf(s: SmrtPackSummary): List<GalleryItem> {
        val shots = s.galleryUrls.map { GalleryItem(full = it, thumb = it) }
        val banner = s.bannerUrl ?: return shots
        return if (s.galleryUrls.contains(banner)) shots else listOf(GalleryItem(full = banner, thumb = banner)) + shots
    }

    override suspend fun versions(packId: String): List<ProjectBuild> = coroutineScope {
        // Summary (for the MC hint) + the retained build listing in parallel. Server
        // order is canonical (publish date ranks across channels, tuples do not). A
        // mirror that has no versions endpoint (or errors) degrades to the single latest.
        val summaryD = async { client.fetchSummary(packId) }
        val buildsD = async { runCatching { client.listBuilds(packId).builds }.getOrDefault(emptyList()) }
        val s = summaryD.await()
        val tags = languages()
        val builds = buildsD.await().map { it.forLanguage(tags) }
        if (builds.isEmpty()) listOf(versionOf(s, null))
        else builds.map { b ->
            ProjectBuild(
                id = b.versionNumber,
                name = b.versionNumber,
                versionNumber = b.versionNumber,
                versionType = b.channel.wire,
                gameVersions = listOf(s.minecraftVersion),
                loaders = emptyList(),
                datePublished = b.datePublished.orEmpty(),
                changelog = b.changelog,
            )
        }
    }

    private fun versionOf(s: SmrtPackSummary, m: SmrtPackManifest?) = ProjectBuild(
        id = s.latestPackVersion,
        name = s.latestPackVersion,
        versionNumber = s.latestPackVersion,
        versionType = VersionChannel.Release.wire,
        gameVersions = listOf(m?.minecraft?.version ?: s.minecraftVersion),
        loaders = m?.loader?.name?.let { listOf(it) } ?: emptyList(),
        datePublished = "",
    )

    companion object {
        /** How often an open Browse asks the mirror whether its listing changed. */
        const val POLL_INTERVAL_MS = 60_000L

        /** The role an owner goes by, the word the catalogue's own teams use. */
        private const val OWNER_ROLE = "Owner"

        private const val COMMUNITY_TIER = "community"
    }
}

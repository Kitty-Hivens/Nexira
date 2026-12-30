package dev.hivens.source.mirror

import dev.hivens.launcher.cache.CacheFactory
import dev.hivens.source.mirror.wire.SmrtCommunityPack
import dev.hivens.source.mirror.wire.SmrtManifestVersions
import dev.hivens.source.mirror.wire.SmrtPackListing
import dev.hivens.source.mirror.wire.SmrtPackManifest
import dev.hivens.source.mirror.wire.SmrtPackSummary
import dev.hivens.cache.Cache
import dev.hivens.cache.CacheConfig
import dev.hivens.cache.PassthroughCache
import dev.hivens.cache.StaleMode
import kotlinx.serialization.builtins.ListSerializer

/**
 * The per-endpoint caches the [dev.hivens.source.mirror.SmrtPackClient] reads through.
 * Built by [from] with the policy each namespace keeps; [passthrough] gives a no-op
 * set for tests and any construction that doesn't wire caching. Modrinth caches moved to
 * [ModrinthCaches] alongside [dev.hivens.launcher.modrinth.ModrinthClient].
 */
class SmrtPackCaches(
    val listing: Cache<SmrtPackListing>,
    val summary: Cache<SmrtPackSummary>,
    val manifest: Cache<SmrtPackManifest>,
    val versions: Cache<SmrtManifestVersions>,
    val community: Cache<List<SmrtCommunityPack>> = PassthroughCache(),
) {
    companion object {
        /**
         * Pack-metadata cache namespaces. The Browse listing is kept for a month and
         * polled while Browse is open. The per-pack summary changes occasionally and is
         * served stale for a day on an outage. Manifests change on a pack release, but
         * pinned-version manifests are immutable and are served stale for a week.
         *
         * Every one of them is read as current, which latest version a pack has above all,
         * so past its TTL a read asks the mirror and keeps the old answer only when the
         * mirror does not answer. A one-shot read used to be handed the old answer with a
         * refresh behind it that the reader never saw, and a pack page showed the build
         * before last while the mirror already listed the new one.
         */
        fun from(f: CacheFactory): SmrtPackCaches {
            val min = 60_000L
            val hour = 60 * min
            val day = 24 * hour
            return SmrtPackCaches(
                // An empty listing is not stored. This one is on disk, so a mirror that
                // answered once with nothing would otherwise serve that nothing for weeks,
                // across restarts -- the case shouldStore is documented for. Kept long
                // because it is what Browse draws while it asks: an open Browse polls the
                // mirror itself (the mirror source module's listing), so the TTL is only when an ambient
                // read considers the copy worth asking about again.
                listing = f.create(
                    "pack-listing",
                    SmrtPackListing.serializer(),
                    CacheConfig(ttlMs = 5 * min, staleTtlMs = 30 * day, staleMode = StaleMode.FallbackOnFailure, shouldStore = { it.packs.isNotEmpty() }),
                ),
                summary = f.create(
                    "pack-summary",
                    SmrtPackSummary.serializer(),
                    CacheConfig(ttlMs = 10 * min, staleTtlMs = day, staleMode = StaleMode.FallbackOnFailure),
                ),
                manifest = f.create(
                    "pack-manifest",
                    SmrtPackManifest.serializer(),
                    CacheConfig(ttlMs = 10 * min, staleTtlMs = 7 * day, staleMode = StaleMode.FallbackOnFailure),
                ),
                versions = f.create(
                    "pack-versions",
                    SmrtManifestVersions.serializer(),
                    CacheConfig(ttlMs = 5 * min, staleTtlMs = day, staleMode = StaleMode.FallbackOnFailure),
                ),
                // Stored even when empty: unlike the official listing, a mirror with no
                // community packs yet is the ordinary answer and not a glitch to wait out.
                community = f.create(
                    "pack-community",
                    ListSerializer(SmrtCommunityPack.serializer()),
                    CacheConfig(ttlMs = 5 * min, staleTtlMs = 30 * day, staleMode = StaleMode.FallbackOnFailure),
                ),
            )
        }

        fun passthrough(): SmrtPackCaches = SmrtPackCaches(
            listing = PassthroughCache(),
            summary = PassthroughCache(),
            manifest = PassthroughCache(),
            versions = PassthroughCache(),
        )
    }
}

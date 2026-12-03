package dev.hivens.launcher.cache

import dev.hivens.core.api.dto.smrt.SmrtCommunityPack
import dev.hivens.core.api.dto.smrt.SmrtManifestVersions
import dev.hivens.core.api.dto.smrt.SmrtPackListing
import dev.hivens.core.api.dto.smrt.SmrtPackManifest
import dev.hivens.core.api.dto.smrt.SmrtPackSummary
import dev.hivens.core.cache.Cache
import dev.hivens.core.cache.PassthroughCache

/**
 * The per-endpoint caches the [dev.hivens.launcher.smrt.SmrtPackClient] reads through.
 * Built from [CacheFactory] in DI; [passthrough] gives a no-op set for tests and
 * any construction that doesn't wire caching. Modrinth caches moved to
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
        fun passthrough(): SmrtPackCaches = SmrtPackCaches(
            listing = PassthroughCache(),
            summary = PassthroughCache(),
            manifest = PassthroughCache(),
            versions = PassthroughCache(),
        )
    }
}

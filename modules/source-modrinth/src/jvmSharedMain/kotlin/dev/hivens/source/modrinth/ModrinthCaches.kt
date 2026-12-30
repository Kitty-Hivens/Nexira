package dev.hivens.source.modrinth

import dev.hivens.cache.StaleMode
import dev.hivens.cache.CacheConfig
import dev.hivens.launcher.cache.CacheFactory
import dev.hivens.source.modrinth.wire.ModrinthProject
import dev.hivens.source.modrinth.wire.ModrinthSearchResponse
import dev.hivens.source.modrinth.wire.ModrinthVersion
import dev.hivens.cache.Cache
import dev.hivens.cache.PassthroughCache

/**
 * Per-endpoint caches the [dev.hivens.source.modrinth.ModrinthClient] reads
 * through. Built from [CacheFactory] in DI; [passthrough] gives a no-op set for
 * tests and any construction that doesn't wire caching.
 */
class ModrinthCaches(
    val project: Cache<ModrinthProject>,
    val version: Cache<ModrinthVersion>,
    /**
     * Search pages by their full URL: the question, the filters, the order and the
     * offset. Kept briefly, because the same page is asked for again every time a
     * reader comes back to a search, opens a project and returns, or flips a kind
     * and flips it back.
     */
    val search: Cache<ModrinthSearchResponse> = PassthroughCache(),
) {
    companion object {
        /**
         * Modrinth metadata caches, with the two kinds told apart.
         *
         * A PUBLISHED VERSION is immutable: its id names one set of files and those files
         * never change, so it is cached for a month and asked for again only when it falls
         * out. The catalogue's own launcher says the same thing about the same records and
         * keeps them effectively forever.
         *
         * A PROJECT is not. Its download count, its updated date and its description are
         * read as current, and this used to hand back an hour-old entry and then anything
         * up to a week old while a refresh ran behind it. A caller reads once, so the week
         * old numbers were what the page showed for the whole visit: a mod with two
         * hundred million downloads reported zero, because the entry predated the field.
         * Thirty minutes is the catalogue launcher's own figure for the same record. The
         * long window stays as a fallback for a machine with no network, which is the one
         * case where an old answer beats no answer.
         */
        fun from(f: CacheFactory): ModrinthCaches {
            val min = 60_000L
            val hour = 60 * min
            val day = 24 * hour
            return ModrinthCaches(
                project = f.create(
                    "modrinth-project",
                    ModrinthProject.serializer(),
                    CacheConfig(ttlMs = 30 * min, staleTtlMs = 7 * day, staleMode = StaleMode.FallbackOnFailure),
                ),
                version = f.create(
                    "modrinth-version",
                    ModrinthVersion.serializer(),
                    CacheConfig(ttlMs = 30 * day, staleTtlMs = 90 * day),
                ),
                // A page is current for minutes: counts and order move, and a search the
                // reader repeats later should see that. Within them it is the same page,
                // and offline the last one beats an error.
                search = f.create(
                    "modrinth-search",
                    ModrinthSearchResponse.serializer(),
                    CacheConfig(ttlMs = 5 * min, staleTtlMs = day, staleMode = StaleMode.FallbackOnFailure, maxEntries = 128),
                    // A page per query, filter set and offset: never served past the day, and
                    // gone from disk after it.
                    maxDiskAgeMs = day,
                ),
            )
        }

        fun passthrough(): ModrinthCaches = ModrinthCaches(
            project = PassthroughCache(),
            version = PassthroughCache(),
        )
    }
}

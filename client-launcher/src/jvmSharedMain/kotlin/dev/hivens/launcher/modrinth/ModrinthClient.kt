package dev.hivens.launcher.modrinth

import dev.hivens.core.api.HttpClientProvider
import dev.hivens.core.net.Digest
import dev.hivens.core.net.DigestAlgorithm
import dev.hivens.core.net.SkipIfPresent
import dev.hivens.core.net.Transfer
import dev.hivens.core.net.TransferEngine
import dev.hivens.core.api.dto.modrinth.ModrinthCategoryTag
import dev.hivens.core.api.dto.modrinth.ModrinthDisclosures
import dev.hivens.core.api.dto.modrinth.ModrinthGameVersion
import dev.hivens.core.api.dto.modrinth.ModrinthLoaderTag
import dev.hivens.core.api.dto.modrinth.ModrinthTeamMember
import dev.hivens.core.api.dto.modrinth.ModrinthProject
import dev.hivens.core.api.dto.modrinth.ModrinthSearchResponse
import dev.hivens.core.api.dto.modrinth.ModrinthHashQuery
import dev.hivens.core.api.dto.modrinth.ModrinthUpdateQuery
import dev.hivens.core.api.dto.modrinth.ModrinthVersion
import dev.hivens.launcher.cache.ModrinthCaches
import dev.hivens.launcher.content.ContentKind
import dev.hivens.core.net.metadataTimeout
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.IOException
import java.net.URLEncoder
import java.nio.file.Files
import java.nio.file.Path

/**
 * HTTP client for Modrinth's public, key-less `/v2` API. Split out of
 * [dev.hivens.launcher.smrt.SmrtPackClient] so the mirror client stays mirror-only
 * and Modrinth can grow into a first-class catalogue source. Uses the "direct"
 * HttpClient (strict TLS, no per-host bypass) -- api.modrinth.com is a public
 * CDN-fronted endpoint that needs none of the SmartyCraft channel's handling.
 */
class ModrinthClient(
    private val httpProvider: HttpClientProvider,
    private val transfers: TransferEngine,
    private val json: Json = DEFAULT_JSON,
    private val caches: ModrinthCaches = ModrinthCaches.passthrough(),
) {
    /**
     * Project metadata for a Modrinth id/slug. One call per id is enough; the
     * cache holds it. Used by the Library Content-tab icon resolver today and
     * the catalogue detail render as Modrinth becomes a browsable source.
     */
    suspend fun resolveProject(projectId: String): ModrinthProject {
        val url = "$API_BASE/v2/project/$projectId"
        return caches.project.get(url) { getJson(url) }
    }

    /**
     * What the author declares this project does -- `GET /v3/project/{id}/disclosures`.
     *
     * The only v3 call in this client. There is no v2 equivalent: disclosures
     * arrived with v3 and the older route does not carry them, so the page reads
     * one endpoint off the other line rather than doing without.
     *
     * An empty list and a failed request must not look the same, which is why
     * this throws rather than swallowing: "the author declared nothing" is an
     * answer a reader can act on, and "we could not ask" is not.
     */
    suspend fun disclosures(projectId: String): ModrinthDisclosures =
        getJson("$API_BASE/v3/project/$projectId/disclosures")

    /**
     * Resolve a specific version. The wire carries `project_id` + `version_id`
     * but not a file URL -- a version can ship multiple files, and the primary
     * one is flagged `primary: true` (see [ModrinthVersion.primaryFile]).
     */
    suspend fun resolveVersion(projectId: String, versionId: String): ModrinthVersion {
        val url = "$API_BASE/v2/project/$projectId/version/$versionId"
        return caches.version.get(url) { getJson(url) }
    }

    /**
     * Identify a file by its SHA1 via `/v2/version_file/{hash}`. Returns the
     * owning version (whose `project_id` leads to the project icon) or null when
     * the hash is unknown to Modrinth (a local / non-Modrinth artifact -- a 404).
     * Backs the Content-tab icon fallback for origin-agnostic instances, where
     * there is no manifest project_id to look up by.
     *
     * Only the 404 answers null. A timeout, a rate limit or a cancelled caller
     * used to come back indistinguishable from it, and callers cache this answer:
     * a mod whose lookup was interrupted was then recorded as one the catalogue
     * has never heard of, for as long as the launcher ran.
     */
    suspend fun versionByHash(sha1: String): ModrinthVersion? =
        getJsonOrNull<ModrinthVersion>("$API_BASE/v2/version_file/$sha1?algorithm=sha1")

    /**
     * Search the catalogue, restricted to modpacks via a project-type facet.
     * Cached briefly by its URL, see [ModrinthCaches.search].
     */
    suspend fun searchModpacks(query: String, offset: Int = 0, limit: Int = 40): ModrinthSearchResponse {
        val q = formEncoded(query)
        val facets = formEncoded("""[["project_type:modpack"]]""")
        val url = "$API_BASE/v2/search?query=$q&facets=$facets&offset=$offset&limit=$limit"
        return caches.search.get(url) { getJson(url) }
    }

    /**
     * Who is credited on a project.
     *
     * A separate call because the project record carries no authors. Returned in
     * the catalogue's own order, which puts nobody first in particular, so the
     * caller sorts.
     */
    suspend fun members(projectId: String): List<ModrinthTeamMember> =
        getJson("$API_BASE/v2/project/$projectId/members")

    /**
     * Every Minecraft version the catalogue knows, newest first.
     *
     * A tag list rather than project data: it is the same for every project and
     * changes when Mojang ships, so the page asks once and folds every project's
     * support against it. Without it a range cannot be computed at all, because
     * nothing else says which versions are adjacent.
     */
    suspend fun gameVersions(): List<ModrinthGameVersion> =
        getJson("$API_BASE/v2/tag/game_version")

    /** All versions of a project, newest-first (Modrinth's default order). */
    suspend fun listVersions(projectId: String): List<ModrinthVersion> =
        getJson("$API_BASE/v2/project/$projectId/version")

    /**
     * The catalogue's categories, each with the group it is filed under and its mark.
     * A tag list: the same for every search, so a caller asks once.
     */
    suspend fun categoryTags(): List<ModrinthCategoryTag> =
        getJson("$API_BASE/v2/tag/category")

    /** The catalogue's loaders and the project types each publishes. */
    suspend fun loaderTags(): List<ModrinthLoaderTag> =
        getJson("$API_BASE/v2/tag/loader")

    /**
     * Search the catalogue for projects of one [kind], narrowed to what runs on a
     * pack when one is named, and by [filters] on top.
     *
     * A blank [mcVersion] drops the game-version narrowing. For mods, [loader]
     * narrows to every loader whose builds the pack runs, see [acceptedLoaders], so a
     * Quilt pack is shown Fabric mods as well, and a blank one drops it. Resource
     * packs and shaders are published for the game rather than for a mod loader, so
     * the loader never narrows them.
     */
    suspend fun searchProjects(
        kind: ContentKind,
        query: String,
        mcVersion: String = "",
        loader: String = "",
        offset: Int = 0,
        limit: Int = 40,
        /** The catalogue's order: `relevance`, `downloads`, `follows`, `newest` or `updated`. */
        index: String = "relevance",
        filters: Collection<SearchFilter> = emptyList(),
    ): ModrinthSearchResponse {
        val pack = buildList {
            if (mcVersion.isNotBlank()) add(SearchFilter(FilterField.GameVersion, mcVersion))
            if (kind == ContentKind.Mod && loader.isNotBlank()) {
                acceptedLoaders(loader, mcVersion).forEach { add(SearchFilter(FilterField.Loader, it)) }
            }
        }
        return search(projectTypeOf(kind), query, pack + filters, offset, limit, index)
    }

    /**
     * Search the catalogue for [projectType] narrowed by [filters], see
     * [searchExpression] for how they combine. Cached briefly by its URL, see
     * [ModrinthCaches.search]: a page asked again within minutes, which is every
     * return to a search, is the same page.
     */
    suspend fun search(
        projectType: String,
        query: String,
        filters: Collection<SearchFilter> = emptyList(),
        offset: Int = 0,
        limit: Int = 40,
        index: String = "relevance",
    ): ModrinthSearchResponse {
        val q = formEncoded(query)
        val expression = formEncoded(searchExpression(projectType, filters))
        val order = formEncoded(index)
        val url = "$API_BASE/v2/search?query=$q&new_filters=$expression&index=$order&offset=$offset&limit=$limit"
        return caches.search.get(url) { getJson(url) }
    }

    /**
     * The versions these file hashes ARE -- `POST /v2/version_files`.
     *
     * The update endpoint answers what is newest in a channel, which is not the
     * same as what is newer than the file asking. Without knowing when the
     * installed file was published, a beta from this June looks "outdated"
     * against a release from last June, and the launcher offers the rollback as
     * an update. This is where that date comes from, for every file at once.
     */
    suspend fun versionsForHashes(hashes: List<String>): Map<String, ModrinthVersion> {
        if (hashes.isEmpty()) return emptyMap()
        val out = mutableMapOf<String, ModrinthVersion>()
        for (chunk in hashes.distinct().chunked(UPDATE_QUERY_CHUNK)) {
            out += postJson<ModrinthHashQuery, Map<String, ModrinthVersion>>(
                "$API_BASE/v2/version_files",
                ModrinthHashQuery(algorithm = "sha1", hashes = chunk),
            )
        }
        return out
    }

    /**
     * For each file hash, the newest version Modrinth has that fits [loaders] and
     * [gameVersions] within [versionTypes] -- `POST /v2/version_files/update_many`.
     *
     * The server answers with the newest MATCHING version, which is not the same
     * question as "is there something newer than what you have": a file already on
     * the newest build gets itself back. Callers compare the returned file's hash
     * against the one they asked about rather than treating every answer as an
     * update.
     *
     * Chunked, because the request body carries every hash and a large instance
     * has hundreds. Uncached on purpose: a stale "no update" is the one answer
     * nobody can act on, and the check runs on an explicit open or click.
     *
     * The value is an ARRAY per hash, and the sibling route `version_files/update`
     * answers the same question with a single object per hash. Verified against
     * the live API rather than read off the docs, which describe neither shape.
     */
    suspend fun latestForHashes(
        hashes: List<String>,
        loaders: List<String>,
        gameVersions: List<String>,
        versionTypes: List<String>,
    ): Map<String, List<ModrinthVersion>> {
        if (hashes.isEmpty()) return emptyMap()
        val out = mutableMapOf<String, List<ModrinthVersion>>()
        for (chunk in hashes.distinct().chunked(UPDATE_QUERY_CHUNK)) {
            val body = ModrinthUpdateQuery(
                algorithm    = "sha1",
                hashes       = chunk,
                loaders      = loaders,
                gameVersions = gameVersions,
                versionTypes = versionTypes,
            )
            out += postJson<ModrinthUpdateQuery, Map<String, List<ModrinthVersion>>>(
                "$API_BASE/v2/version_files/update_many",
                body,
            )
        }
        return out
    }

    /**
     * The build of [projectId] this pack should take, or null when none runs on it.
     * The rule is [chooseBuild].
     *
     * Null MEANS there is none. It used to fall back on the newest build overall,
     * which every caller then read as "here is the one for you" and installed: a
     * jar for another loader, or another game version, put into the folder without
     * a word. All three callers already treat null as "this project does not
     * support this pack", so the fallback was contradicting the only readings of
     * its own result.
     */
    suspend fun newestMatchingVersion(projectId: String, mcVersion: String, loader: String): ModrinthVersion? =
        chooseBuild(listVersions(projectId), mcVersion, loader)

    /**
     * Fetch a file to [target]; a file already there is left alone.
     *
     * Held to [sha1], which every caller has from the version metadata it took the
     * url from. Without one the transfer is still retried and resumed, and nothing
     * proves the bytes.
     */
    suspend fun downloadTo(url: String, target: Path, sha1: String? = null): Unit = withContext(Dispatchers.IO) {
        if (Files.exists(target)) return@withContext
        transfers.fetch(
            Transfer(
                url = url,
                dest = target,
                expect = sha1?.let { Digest(DigestAlgorithm.SHA1, it) },
                userAgent = USER_AGENT,
                skip = SkipIfPresent.Presence,
            ),
        )
    }

    // Every read below runs on IO, request and decode both, so a caller may ask from
    // the UI thread. A screen or a crumb asking straight out of a composition decoded
    // a whole payload on the event thread, and a rule that each caller remember to
    // switch first had already been missed in several.
    private suspend inline fun <reified B, reified T> postJson(url: String, body: B): T = withContext(Dispatchers.IO) {
        val resp: HttpResponse = httpProvider.current.post(url) {
            headers.append("User-Agent", USER_AGENT)
            headers.append("Accept", "application/json")
            contentType(ContentType.Application.Json)
            // Encoded here rather than handed over as an object: this client is
            // shared with the mirror's, whose content negotiation is configured
            // elsewhere, and the body's shape is part of the request contract.
            setBody(json.encodeToString(body))
            metadataTimeout()
        }
        if (!resp.status.isSuccess()) {
            val text = runCatching { resp.bodyAsText() }.getOrDefault("")
            throw IOException("POST $url failed: ${resp.status} body=$text")
        }
        json.decodeFromString<T>(resp.bodyAsText())
    }

    private suspend inline fun <reified T> getJson(url: String): T = withContext(Dispatchers.IO) {
        val resp = requestJson(url)
        failUnlessSuccess(resp, url)
        json.decodeFromString<T>(resp.bodyAsText())
    }

    /**
     * As [getJson], but a 404 is an answer rather than a failure: the catalogue
     * has no such thing. Every other status still throws, so "we could not ask"
     * never reads as "there is nothing to find".
     */
    private suspend inline fun <reified T> getJsonOrNull(url: String): T? = withContext(Dispatchers.IO) {
        val resp = requestJson(url)
        if (resp.status == HttpStatusCode.NotFound) return@withContext null
        failUnlessSuccess(resp, url)
        json.decodeFromString<T>(resp.bodyAsText())
    }

    /** The GET every metadata read here shares: the agent, the accept, the tighter timeout. */
    private suspend fun requestJson(url: String): HttpResponse = httpProvider.current.get(url) {
        headers.append("User-Agent", USER_AGENT)
        headers.append("Accept", "application/json")
        metadataTimeout()
    }

    private suspend fun failUnlessSuccess(resp: HttpResponse, url: String) {
        if (resp.status.isSuccess()) return
        val body = runCatching { resp.bodyAsText() }.getOrDefault("")
        throw IOException("GET $url failed: ${resp.status} body=$body")
    }

    companion object {
        /** The catalogue's project type for what lands in a [kind] folder. */
        fun projectTypeOf(kind: ContentKind): String = when (kind) {
            ContentKind.Mod -> "mod"
            ContentKind.ResourcePack -> "resourcepack"
            ContentKind.ShaderPack -> "shader"
        }

        const val API_BASE = "https://api.modrinth.com"
        private const val USER_AGENT = "Nexira-modrinth-client"

        /**
         * Hashes per update query. Modrinth accepts far more, but the body is
         * echoed in full on a failure and a chunked run reports progress that
         * moves; a folder of two hundred mods is two requests either way.
         */
        private const val UPDATE_QUERY_CHUNK = 100

        // Same tolerance as the mirror client: ignore unknown fields so a
        // Modrinth payload that grows new keys does not break the decode.
        val DEFAULT_JSON = Json {
            ignoreUnknownKeys = true
            isLenient = true
            encodeDefaults = false
        }
    }
}

/**
 * [text] as a query parameter value, UTF-8, a space as `+`. The charset is named, not
 * passed as a `Charset`: that overload of [URLEncoder.encode] exists on Android only
 * from API 33, and below it the call fails at run time.
 */
private fun formEncoded(text: String): String = URLEncoder.encode(text, "UTF-8")

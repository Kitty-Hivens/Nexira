package dev.hivens.source.mirror

import dev.hivens.cache.Cache
import dev.hivens.cache.CacheConfig
import dev.hivens.cache.PassthroughCache
import dev.hivens.http.HttpClientProvider
import dev.hivens.launcher.cache.CacheFactory
import dev.hivens.transfer.metadataTimeout
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.encodeURLPathPart
import io.ktor.http.isSuccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.io.IOException

/**
 * Where a file is downloaded from that a manifest names by a project and a version on Modrinth. It is how the mirror
 * writes such a file down, so it is read here, whether or not Modrinth is a source of this launcher.
 */
class PinnedFiles(private val http: HttpClientProvider, private val kept: Cache<String> = PassthroughCache()) {

    /**
     * The address of the version's primary file, or of its first where none is marked: a version often carries its sources
     * and signatures beside the file to install.
     */
    suspend fun urlOf(projectId: String, versionId: String): String {
        val url = "$API/project/${projectId.encodeURLPathPart()}/version/${versionId.encodeURLPathPart()}"
        return kept.get(url) {
            withContext(Dispatchers.IO) {
                val answer = http.current.get(url) { metadataTimeout() }
                if (!answer.status.isSuccess()) throw IOException("GET $url failed: ${answer.status}")
                val files = json.decodeFromString<Version>(answer.bodyAsText()).files
                (files.firstOrNull { it.primary } ?: files.firstOrNull() ?: throw IOException("$url names no file")).url
            }
        }
    }

    @Serializable
    private data class Version(val files: List<File> = emptyList())

    @Serializable
    private data class File(val url: String, val primary: Boolean = false)

    companion object {
        private const val API = "https://api.modrinth.com/v2"
        private const val DAY_MS = 24L * 60 * 60 * 1000
        private val json = Json { ignoreUnknownKeys = true }

        /** What was answered, kept on disk: the files of a version do not change once it is published. */
        fun kept(caches: CacheFactory): Cache<String> =
            caches.create("mirror-pinned-file", String.serializer(), CacheConfig(ttlMs = 30 * DAY_MS, staleTtlMs = 90 * DAY_MS))
    }
}

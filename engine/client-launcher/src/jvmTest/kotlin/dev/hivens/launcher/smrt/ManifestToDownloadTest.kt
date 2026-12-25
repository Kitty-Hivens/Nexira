package dev.hivens.launcher.smrt

import dev.hivens.http.HttpClientProvider
import dev.hivens.launcher.cache.CacheFactory
import dev.hivens.launcher.cache.SmrtPackCaches
import dev.hivens.clock.SystemClock
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import java.io.IOException
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json

/** The one read of a manifest the mirror counts, and what it is not. */
class ManifestToDownloadTest {
    private val dir = Files.createTempDirectory("manifest-to-download")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /** Each request's address and the word on it, null without one. */
    private val asked = mutableListOf<Pair<String, String?>>()
    private var down = false
    private var latest = "1.0.0"

    private val client = run {
        val http = HttpClient(
            MockEngine { request ->
                asked += request.url.encodedPath to request.headers["smrt-download-reason"]
                if (down) respond("", HttpStatusCode.ServiceUnavailable) else respond(manifest(request.url.encodedPath.substringAfter("/manifest/", latest)), HttpStatusCode.OK, headersOf("Content-Type", "application/json"))
            },
        )
        SmrtPackClient(HttpClientProvider { http }, "https://mirror.test", json, SmrtPackCaches.from(CacheFactory(rootDir = dir, json = json, scope = scope, clock = SystemClock)))
    }

    @AfterTest
    fun cleanup() {
        scope.cancel()
        dir.toFile().deleteRecursively()
    }

    @Test
    fun `a build looked at before is asked for again with the reason, once`(): Unit = runBlocking {
        client.fetchManifestVersion("test", "1.0.0")
        client.manifestToDownload("test", "1.0.0", DownloadReason.Install)
        client.fetchManifestVersion("test", "1.0.0")
        val path = "/v1/packs/test/manifest/1.0.0"
        assertEquals(listOf(path to null, path to "install"), asked, "and a look afterwards is served from what it brought")
    }

    /** An update that applies itself is held back or not by what the check made of the build it read. */
    @Test
    fun `the latest downloaded is the one the check read, whatever was published since`(): Unit = runBlocking {
        latest = "2.0.0"
        client.fetchManifest("test")
        latest = "3.0.0"
        assertEquals("2.0.0", client.latestToDownload("test", "1.0.0", DownloadReason.Update).packVersion)
        assertEquals(listOf("/v1/packs/test/manifest" to null, "/v1/packs/test/manifest/2.0.0" to "update"), asked)
    }

    @Test
    fun `a latest nobody has read is one request, and one the pack is already on is not a download`(): Unit = runBlocking {
        client.latestToDownload("test", "0.9.0", DownloadReason.Update)
        client.latestToDownload("test", "1.0.0", DownloadReason.Update)
        assertEquals(listOf<Pair<String, String?>>("/v1/packs/test/manifest" to null), asked)
    }

    @Test
    fun `a mirror that does not answer leaves the copy in hand, and without one the failure is told`(): Unit = runBlocking {
        client.fetchManifestVersion("test", "1.0.0")
        down = true
        assertEquals("1.0.0", client.manifestToDownload("test", "1.0.0", DownloadReason.Install).packVersion)
        assertFailsWith<IOException> { client.manifestToDownload("test", "2.0.0", DownloadReason.Install) }
    }

    private companion object {
        fun manifest(version: String) = """
            {"schema_version":2,"pack_id":"test","pack_version":"$version","generated_at":"now","minecraft":{"version":"1.20.1"},
            "loader":{"name":"vanilla","version":""},"java":{"major":17},"mods":[],"assets":[]}
        """.trimIndent()
    }
}

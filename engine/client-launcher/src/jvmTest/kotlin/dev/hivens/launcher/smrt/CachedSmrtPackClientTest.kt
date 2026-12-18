package dev.hivens.launcher.smrt

import dev.hivens.http.HttpClientProvider
import dev.hivens.core.api.dto.smrt.SmrtManifestVersions
import dev.hivens.core.api.dto.smrt.SmrtPackListing
import dev.hivens.core.api.dto.smrt.SmrtPackManifest
import dev.hivens.core.api.dto.smrt.SmrtPackSummary
import dev.hivens.cache.Cache
import dev.hivens.cache.CacheConfig
import dev.hivens.cache.PassthroughCache
import dev.hivens.launcher.cache.CacheFactory
import dev.hivens.launcher.cache.SmrtPackCaches
import dev.hivens.test.TestClock
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.utils.io.ByteReadChannel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.atomic.AtomicInteger
import kotlin.io.path.deleteRecursively
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class CachedSmrtPackClientTest {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val mirror = "https://mirror.test"
    private lateinit var dir: Path
    private var factory: CacheFactory? = null

    @BeforeTest
    fun setUp() {
        dir = Files.createTempDirectory("cached-smrt-test-")
    }

    @OptIn(kotlin.io.path.ExperimentalPathApi::class)
    @AfterTest
    fun tearDown() {
        // Release the Xodus handles before deleting the dir -- Windows can't
        // remove a file another handle still holds open (POSIX unlink-open hides
        // this on Linux/macOS), so an unclosed env fails tearDown only there.
        factory?.close()
        factory = null
        dir.deleteRecursively()
    }

    private val listingBody =
        """{"schema_version":2,"generated_at":"t","packs":[]}"""
    private val manifestBody =
        """{"schema_version":2,"pack_id":"p","pack_version":"1","generated_at":"t",""" +
            """"minecraft":{"version":"1.21.1"},"loader":{"name":"neoforge","version":"21"},"java":{"major":21}}"""

    /** A counting MockEngine that answers any GET with [body]. */
    private fun provider(counter: AtomicInteger, body: String): HttpClientProvider = provider(counter) { body }

    /** A counting MockEngine that answers any GET with what [body] says now, or a 503 where it says null. */
    private fun provider(counter: AtomicInteger, body: () -> String?): HttpClientProvider {
        val client = HttpClient(MockEngine) {
            engine {
                addHandler {
                    counter.incrementAndGet()
                    val now = body()
                    respond(
                        content = ByteReadChannel((now ?: "").toByteArray()),
                        status = if (now == null) HttpStatusCode.ServiceUnavailable else HttpStatusCode.OK,
                        headers = headersOf("Content-Type", "application/json"),
                    )
                }
            }
        }
        return HttpClientProvider { client }
    }

    private fun manifest(version: String) = manifestBody.replace(""""pack_version":"1"""", """"pack_version":"$version"""")

    /** The caches as the launcher builds them, policy and all, over this test's clock and directory. */
    private fun TestScope.launcherCaches(clock: TestClock): SmrtPackCaches {
        val f = CacheFactory(
            rootDir = dir.resolve("cache"),
            json = json,
            scope = this,
            clock = clock,
            ioDispatcher = UnconfinedTestDispatcher(testScheduler),
        )
        factory = f
        return SmrtPackCaches.from(f)
    }

    private fun TestScope.caches(
        clock: TestClock,
        listingConfig: CacheConfig<SmrtPackListing> = CacheConfig(ttlMs = 1_000, staleTtlMs = 100_000),
        manifestConfig: CacheConfig<SmrtPackManifest> = CacheConfig(ttlMs = 10_000_000, staleTtlMs = Long.MAX_VALUE),
    ): SmrtPackCaches {
        val f = CacheFactory(
            rootDir = dir.resolve("cache"),
            json = json,
            scope = this,
            clock = clock,
            ioDispatcher = UnconfinedTestDispatcher(testScheduler),
        )
        factory = f
        return SmrtPackCaches(
            listing = f.create("pack-listing", SmrtPackListing.serializer(), listingConfig),
            summary = f.create("pack-summary", SmrtPackSummary.serializer(), CacheConfig(ttlMs = 10_000_000)),
            manifest = f.create("pack-manifest", SmrtPackManifest.serializer(), manifestConfig),
            versions = f.create("pack-versions", SmrtManifestVersions.serializer(), CacheConfig(ttlMs = 10_000_000)),
        )
    }

    @Test
    fun `past its TTL a single manifest read answers the build the mirror publishes now`() = runTest {
        var published = "1"
        val clock = TestClock()
        val client = SmrtPackClient(provider(AtomicInteger(0)) { manifest(published) }, mirror, json, launcherCaches(clock))

        assertEquals("1", client.fetchManifest("p").packVersion)
        published = "2"
        clock.advance(11 * 60_000L)
        assertEquals("2", client.fetchManifest("p").packVersion, "a page reading once must not be handed the build before last")
    }

    @Test
    fun `past its TTL a mirror that does not answer leaves the last manifest standing`() = runTest {
        var published: String? = manifest("1")
        val clock = TestClock()
        val client = SmrtPackClient(provider(AtomicInteger(0)) { published }, mirror, json, launcherCaches(clock))

        assertEquals("1", client.fetchManifest("p").packVersion)
        published = null
        clock.advance(11 * 60_000L)
        assertEquals("1", client.fetchManifest("p").packVersion, "offline, the old answer beats an error")
    }

    @Test
    fun `repeated listPacks hits the network once`() = runTest {
        val counter = AtomicInteger(0)
        val client = SmrtPackClient(provider(counter, listingBody), mirror, json, caches(TestClock()))

        client.listPacks()
        client.listPacks()
        client.listPacks()
        assertEquals(1, counter.get(), "warm cache must not re-hit the mirror")
    }

    @Test
    fun `stale listing serves cached value then revalidates`() = runTest {
        val counter = AtomicInteger(0)
        val clock = TestClock()
        val client = SmrtPackClient(provider(counter, listingBody), mirror, json, caches(clock))

        client.listPacks()                 // miss -> 1 network call
        assertEquals(1, counter.get())
        clock.advance(2_000)               // past the 1s TTL -> stale
        client.listPacks()                 // serves stale, triggers background refresh
        // The refresh is fire-and-forget through Ktor, whose call is not bound to
        // the virtual scheduler -- advanceUntilIdle() can return before the
        // background read lands (rare, timing-dependent; surfaced on a slower CI
        // runner). Await the observable effect within a real-time bound instead.
        advanceUntilIdle()
        withContext(Dispatchers.Default) {
            withTimeout(5_000) { while (counter.get() < 2) delay(10) }
        }
        assertEquals(2, counter.get(), "stale read revalidates exactly once in the background")
    }

    @Test
    fun `invalidate forces the next listPacks to refetch`() = runTest {
        val counter = AtomicInteger(0)
        val smrtCaches = caches(TestClock())
        val client = SmrtPackClient(provider(counter, listingBody), mirror, json, smrtCaches)

        client.listPacks()
        assertEquals(1, counter.get())
        smrtCaches.listing.invalidate("$mirror/v1/packs")
        client.listPacks()
        assertEquals(2, counter.get(), "post-invalidate listPacks reloads")
    }

    @Test
    fun `forceRefresh reaches the mirror while the cached listing is still fresh`() = runTest {
        val counter = AtomicInteger(0)
        val client = SmrtPackClient(provider(counter, listingBody), mirror, json, caches(TestClock()))

        client.listPacks()
        client.listPacks()
        assertEquals(1, counter.get(), "an ambient read stays on the warm cache")

        client.listPacks(forceRefresh = true)
        assertEquals(2, counter.get(), "a poll must not be answered from cache")
    }

    @Test
    fun `forceRefresh reaches the mirror while the cached manifest is still fresh`() = runTest {
        val counter = AtomicInteger(0)
        val client = SmrtPackClient(provider(counter, manifestBody), mirror, json, caches(TestClock()))

        client.fetchManifest("p")
        client.fetchManifest("p")
        assertEquals(1, counter.get(), "an ambient read stays on the warm cache")

        client.fetchManifest("p", forceRefresh = true)
        assertEquals(2, counter.get(), "an explicit check must not be answered from cache")
    }

    @Test
    fun `invalidatePack drops the views an applied update makes stale`() = runTest {
        val counter = AtomicInteger(0)
        val client = SmrtPackClient(provider(counter, manifestBody), mirror, json, caches(TestClock()))

        client.fetchManifest("p")
        assertEquals(1, counter.get())

        client.invalidatePack("p")

        client.fetchManifest("p")
        assertEquals(2, counter.get(), "the current manifest reloads after an apply")
    }

    @Test
    fun `a pinned manifest survives invalidatePack because it cannot go stale`() = runTest {
        val counter = AtomicInteger(0)
        val client = SmrtPackClient(provider(counter, manifestBody), mirror, json, caches(TestClock()))

        client.fetchManifestVersion("p", "1")
        assertEquals(1, counter.get())

        client.invalidatePack("p")

        client.fetchManifestVersion("p", "1")
        assertEquals(1, counter.get(), "a version-pinned manifest is immutable and stays cached")
    }

    @Test
    fun `a pinned manifest version is fetched once and stays cached`() = runTest {
        val counter = AtomicInteger(0)
        val clock = TestClock()
        val client = SmrtPackClient(provider(counter, manifestBody), mirror, json, caches(clock))

        client.fetchManifestVersion("p", "1")
        clock.advance(60_000)              // well within the long manifest TTL
        client.fetchManifestVersion("p", "1")
        assertEquals(1, counter.get(), "immutable pinned manifest stays a warm hit")
    }
}

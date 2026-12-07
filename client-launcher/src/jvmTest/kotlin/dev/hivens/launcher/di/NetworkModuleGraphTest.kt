package dev.hivens.launcher.di

import dev.hivens.http.HttpClientProvider
import dev.hivens.accounts.api.AccountAppearances
import dev.hivens.accounts.api.SkinUploader
import dev.hivens.auth.smartycraft.BridgeConfig
import dev.hivens.auth.smartycraft.SmartyCraftSite
import dev.hivens.core.security.SslBypassStore
import io.ktor.client.engine.okhttp.OkHttpEngine
import okhttp3.Call
import java.nio.file.Files
import java.nio.file.Path
import java.time.Instant
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNotSame
import kotlin.test.assertSame

/**
 * The channel graph is assembled from lambdas, so a service that is no longer
 * declared compiles fine and fails at first resolution -- during the services'
 * start, on the boot path. These resolve every network service a launch touches,
 * which is the cheapest thing that turns that crash into a red test.
 */
class NetworkModuleGraphTest {

    private lateinit var dataDir: Path
    private lateinit var graph: TestServices

    @BeforeTest
    fun setup() {
        dataDir = Files.createTempDirectory("nexira-network-graph-test-")
        graph = TestServices {
            single { dataDir }
            network()
        }
    }

    @AfterTest
    fun teardown() {
        graph.close()
        Files.walk(dataDir).use { walk ->
            walk.sorted(Comparator.reverseOrder()).forEach { entry -> Files.deleteIfExists(entry) }
        }
    }

    @Test
    fun `every network binding resolves`() {
        graph.get<BridgeConfig>()
        graph.get<DirectHttp>().client
        graph.get<BypassHttp>().client
        graph.get<HttpClientProvider>()
        graph.get<DirectChannel>().provider
        graph.get<Call.Factory>()
        graph.get<SkinUploader>()
        graph.get<AccountAppearances>()
        graph.get<SslBypassStore>()
    }

    @Test
    fun `the insecure channel is a distinct client from the direct one`() {
        // The bypass exists to drop certificate verification for one host. If
        // both channels collapsed onto the same client, accepting a bypass
        // would either do nothing or widen to every host we talk to.
        assertNotSame(
            graph.get<DirectHttp>().client,
            graph.get<BypassHttp>().client,
        )
    }

    /**
     * OkHttp follows a redirect from https to plaintext http unless told not to,
     * and the Ktor client on top refuses that downgrade only when the redirect
     * reaches it. The direct channel fetches what a pack manifest names.
     */
    @Test
    fun `the direct channel leaves redirects to the client that refuses a downgrade`() {
        val engine = graph.get<DirectChannel>().provider.current.engine as OkHttpEngine
        val okHttp = assertNotNull(engine.config.preconfigured)
        assertFalse(okHttp.followRedirects)
        assertFalse(okHttp.followSslRedirects)
    }

    @Test
    fun `the default channel follows the bypass state per request`() {
        val provider = graph.get<HttpClientProvider>()
        // The site's host, which is what the question about a certificate is keyed by: the bridge
        // carries one that validates, and the site is what is still read directly.
        val host = SmartyCraftSite.HOST

        val bypasses = graph.get<SslBypassStore>()
        val strict = provider.current
        bypasses.grant(host, Instant.now().plusSeconds(60))
        val bypassed = provider.current
        bypasses.revoke(host)

        // The provider is a singleton, so a grant that arrives mid-session only
        // reaches the next call if the selector re-reads the bypass set rather
        // than capturing a client at construction.
        assertNotSame(strict, bypassed)
        assertSame(strict, provider.current)
    }
}

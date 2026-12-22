package dev.hivens.launcher.di

import dev.hivens.http.HttpClientProvider
import dev.hivens.auth.smartycraft.BridgeConfig
import dev.hivens.launcher.network.UpstreamSite
import io.ktor.client.engine.okhttp.OkHttpEngine
import okhttp3.Call
import okhttp3.OkHttpClient
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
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
        graph.get<HttpClientProvider>().current
        graph.get<Call.Factory>()
        graph.get<UpstreamSite>()
    }

    @Test
    fun `the pictures go out on the client everything else does`() {
        assertSame<Any>(graph.get<OkHttpClient>(), graph.get<Call.Factory>())
    }

    /**
     * OkHttp follows a redirect from https to plaintext http unless told not to,
     * and the Ktor client on top refuses that downgrade only when the redirect
     * reaches it. This client fetches what a pack manifest names.
     */
    @Test
    fun `redirects are left to the client that refuses a downgrade`() {
        val engine = graph.get<HttpClientProvider>().current.engine as OkHttpEngine
        val okHttp = assertNotNull(engine.config.preconfigured)
        assertFalse(okHttp.followRedirects)
        assertFalse(okHttp.followSslRedirects)
    }
}

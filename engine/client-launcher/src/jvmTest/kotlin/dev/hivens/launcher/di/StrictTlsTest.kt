package dev.hivens.launcher.di

import com.sun.net.httpserver.HttpsConfigurator
import com.sun.net.httpserver.HttpsServer
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import java.net.InetSocketAddress
import java.nio.file.Files
import java.nio.file.Path
import javax.net.ssl.SSLException
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertFailsWith

/** The one client refuses a certificate nobody signed, driven by a real handshake. */
class StrictTlsTest {

    private lateinit var dataDir: Path
    private lateinit var graph: TestServices
    private lateinit var server: HttpsServer

    @BeforeTest
    fun setup() {
        dataDir = Files.createTempDirectory("nexira-strict-tls-test-")
        graph = TestServices {
            single { dataDir }
            network()
        }
        val certificate = HeldCertificate.Builder().addSubjectAlternativeName(HOST).build()
        server = HttpsServer.create(InetSocketAddress(HOST, 0), 0)
        server.httpsConfigurator = HttpsConfigurator(HandshakeCertificates.Builder().heldCertificate(certificate).build().sslContext())
        server.createContext("/") { exchange -> exchange.use { it.sendResponseHeaders(200, -1) } }
        server.start()
    }

    @AfterTest
    fun teardown() {
        server.stop(0)
        graph.close()
        Files.walk(dataDir).use { walk ->
            walk.sorted(Comparator.reverseOrder()).forEach { entry -> Files.deleteIfExists(entry) }
        }
    }

    // SSLException and not a subclass: which check reports first is the JSSE's own business.
    @Test
    fun `a certificate nobody signed is refused`() {
        assertFailsWith<SSLException> {
            graph.get<OkHttpClient>().newCall(Request.Builder().url("https://$HOST:${server.address.port}/").build()).execute().close()
        }
    }

    private companion object {
        // By literal, since localhost resolves to two addresses and the failure of either could be the one reported.
        const val HOST = "127.0.0.1"
    }
}

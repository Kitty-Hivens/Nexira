package dev.hivens.update.module

import dev.hivens.http.HttpClientProvider
import dev.hivens.transfer.AdaptiveGate
import dev.hivens.transfer.TransferEngine
import dev.hivens.update.sets.KEY_ALGORITHM
import dev.hivens.update.sets.Layer
import dev.hivens.update.sets.LayerBlob
import dev.hivens.update.sets.LayerFile
import dev.hivens.update.sets.ReleaseIndex
import dev.hivens.update.sets.SetStore
import dev.hivens.update.sets.SignedIndex
import dev.hivens.update.sets.TrustedKey
import dev.hivens.update.sets.encode
import dev.hivens.update.api.LayerState
import dev.hivens.update.api.UpdatePhase
import dev.hivens.update.api.UpdateUrgency
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.utils.io.ByteReadChannel
import kotlinx.coroutines.runBlocking
import java.io.ByteArrayOutputStream
import java.net.UnknownHostException
import java.nio.file.Files
import java.nio.file.Path
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.spec.ECGenParameterSpec
import java.util.Base64
import kotlin.io.path.createTempDirectory
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** The update finds a release, makes its set from what changed, switches to it, and says what it does at every step. */
class UpdateRunnerTest {

    private val dir: Path = createTempDirectory("update-runner")
    private val store = SetStore(dir.resolve("app"))
    private val keys = KeyPairGenerator.getInstance(KEY_ALGORITHM).apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
    private val trusted = listOf(TrustedKey("test", Base64.getEncoder().encodeToString(keys.public.encoded)))

    @AfterTest
    fun cleanUp() {
        val _ = dir.toFile().deleteRecursively()
    }

    private fun sha(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    /** The assets of a release made from [layers], each a layer id to its files, served under one base. */
    private fun release(version: String, layers: Map<String, Map<String, String>>): Map<String, ByteArray> {
        val src = Files.createDirectories(dir.resolve("src-$version"))
        val built = layers.map { (id, files) ->
            files.forEach { (path, text) -> Files.createDirectories(src.resolve(path).parent); src.resolve(path).writeText(text) }
            val entries = files.mapValues { (_, text) -> LayerFile(text.length.toLong(), sha(text.toByteArray())) }
            val probe = Layer(id, "$id-$version.layer", 0, "0".repeat(64), entries)
            val blob = ByteArrayOutputStream().also { LayerBlob.write(probe, src, it) }.toByteArray()
            probe.copy(size = blob.size.toLong(), sha256 = sha(blob)) to blob
        }
        val index = ReleaseIndex(version = version, platform = "linux-x64", layers = built.map { it.first })
        val bytes = index.encode()
        return mapOf(
            GitHubReleases.indexName("linux-x64") to bytes,
            "${GitHubReleases.indexName("linux-x64")}.sig" to SignedIndex.sign(bytes, "test", keys.private),
        ) + built.associate { (layer, blob) -> layer.asset to blob }
    }

    private val served = ArrayList<String>()

    private fun engine(assets: () -> Map<String, ByteArray>): TransferEngine {
        val client = HttpClient(MockEngine { req ->
            val name = req.url.encodedPath.substringAfterLast('/')
            if (req.url.host == "down.test") return@MockEngine respond("down", HttpStatusCode.ServiceUnavailable)
            synchronized(served) { served += name }
            val body = assets()[name] ?: return@MockEngine respond("no", HttpStatusCode.NotFound)
            respond(ByteReadChannel(body), HttpStatusCode.OK, headersOf(HttpHeaders.ContentLength, body.size.toString()))
        })
        return TransferEngine(HttpClientProvider { client }, gate = AdaptiveGate(initial = 2, min = 1, max = 2), backoffMs = listOf(0L, 0L, 0L))
    }

    private fun runner(running: String, location: () -> ReleaseLocation?, assets: () -> Map<String, ByteArray>, ask: Boolean = false) = UpdateRunner(
        store = store,
        engine = engine(assets),
        trusted = trusted,
        platform = "linux-x64",
        running = running,
        locate = { location() },
        network = { },
        stateFile = dir.resolve("update-state.json"),
        fetchWithoutAsking = { !ask },
    )

    private val v250 = release("2.5.0", mapOf("runtime" to mapOf("bin/java" to "jvm"), "app" to mapOf("lib/nexira.jar" to "one")))
    private val v251 = release("2.5.1", mapOf("runtime" to mapOf("bin/java" to "jvm"), "app" to mapOf("lib/nexira.jar" to "two")))

    @Test
    fun `a newer release is made from its layers and runs from the next start`() = runBlocking {
        val runner = runner("2.4.8", { ReleaseLocation("2.5.0", listOf("https://example.test/r")) }, { v250 })

        assertEquals(UpdateRunner.Outcome.Done, runner.once())

        assertEquals(UpdatePhase.Ready, runner.state.value.phase)
        assertEquals("2.5.0", store.current()?.index?.version)
        assertEquals("one", store.current()!!.files.resolve("lib/nexira.jar").readText())
    }

    @Test
    fun `the next release fetches only the layer that changed and says the other is kept`() = runBlocking {
        runner("2.4.8", { ReleaseLocation("2.5.0", listOf("https://example.test/r")) }, { v250 }).once()
        served.clear()
        val runner = runner("2.5.0", { ReleaseLocation("2.5.1", listOf("https://example.test/r")) }, { v251 })

        runner.once()

        assertTrue(served.none { it.startsWith("runtime-") }, "the runtime was fetched again: $served")
        assertTrue(served.any { it.startsWith("app-") })
        val layers = runner.state.value.layers.associate { it.id to it.state }
        assertEquals(LayerState.Kept, layers["runtime"])
        assertEquals(LayerState.Done, layers["app"])
    }

    @Test
    fun `the newest version running is up to date and fetches nothing`() = runBlocking {
        val runner = runner("2.5.0", { ReleaseLocation("2.5.0", listOf("https://example.test/r")) }, { v250 })
        runner.once()
        assertEquals(UpdatePhase.UpToDate, runner.state.value.phase)
        assertTrue(served.isEmpty())
    }

    @Test
    fun `no network at all is waited out rather than counted as a failure`() = runBlocking {
        val runner = runner("2.4.8", { throw UnknownHostException("api.github.com") }, { v250 })
        assertEquals(UpdateRunner.Outcome.Offline, runner.once())
        assertEquals(UpdatePhase.WaitingForNetwork, runner.state.value.phase)
    }

    @Test
    fun `an index signed by no trusted key is refused and nothing of it is fetched`() = runBlocking {
        val forged = v250.toMutableMap().apply {
            val bytes = getValue(GitHubReleases.indexName("linux-x64"))
            val stranger = KeyPairGenerator.getInstance(KEY_ALGORITHM).apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
            put("${GitHubReleases.indexName("linux-x64")}.sig", SignedIndex.sign(bytes, "test", stranger.private))
        }
        val runner = runner("2.4.8", { ReleaseLocation("2.5.0", listOf("https://example.test/r")) }, { forged })

        assertEquals(UpdateRunner.Outcome.Failed, runner.once())

        assertIs<UpdatePhase.Failed>(runner.state.value.phase)
        assertTrue(served.none { it.endsWith(".layer") }, "a layer of a forged index was fetched")
        assertEquals(null, store.current())
    }

    @Test
    fun `a launcher started after an update was made says it is ready`() = runBlocking {
        runner("2.4.8", { ReleaseLocation("2.5.0", listOf("https://example.test/r")) }, { v250 }).once()
        val again = runner("2.4.8", { null }, { v250 })
        assertEquals(UpdatePhase.Ready, again.state.value.phase)
        assertEquals("2.5.0", again.state.value.target)
    }

    @Test
    fun `where the person is asked first a release waits for their word, and the word holds across a restart`() = runBlocking {
        val at = { ReleaseLocation("2.5.0", listOf("https://example.test/r"), notes = "What is new.", urgency = UpdateUrgency.Critical, page = "https://example.test/page") }
        val first = runner("2.4.8", at, { v250 }, ask = true)

        first.once()

        assertEquals(UpdatePhase.Available, first.state.value.phase)
        assertEquals("2.5.0", first.state.value.target)
        assertEquals(UpdateUrgency.Critical, first.state.value.urgency)
        assertTrue(served.isEmpty(), "nothing is fetched before the person asks: $served")
        assertEquals(UpdatePhase.Available, runner("2.4.8", at, { v250 }, ask = true).state.value.phase, "a launcher started again says it is waiting")

        first.fetch()
        val restarted = runner("2.4.8", at, { v250 }, ask = true)
        restarted.once()

        assertEquals(UpdatePhase.Ready, restarted.state.value.phase, "the word given before the restart still holds")
        assertEquals("https://example.test/page", restarted.state.value.page)
        assertEquals("2.5.0", store.current()?.index?.version)
    }

    @Test
    fun `a host that cannot be reached falls back to the next source`() = runBlocking {
        val runner = runner("2.4.8", { ReleaseLocation("2.5.0", listOf("https://down.test/r", "https://mirror.test/r")) }, { v250 })
        assertEquals(UpdateRunner.Outcome.Done, runner.once())
        assertEquals("2.5.0", store.current()?.index?.version)
    }
    @Test
    fun `a state file that cannot be read starts the update from asking`() = runBlocking {
        dir.resolve("update-state.json").writeText("{ not json")
        val runner = runner("2.4.8", { null }, { v250 })
        assertEquals(UpdatePhase.Checking, runner.state.value.phase)
        assertEquals(null, runner.state.value.target)
        runner.once()
        assertEquals(UpdatePhase.UpToDate, runner.state.value.phase)
    }

    @Test
    fun `a failure is kept across a restart and the target that ran since is dropped`() = runBlocking {
        val failing = runner("2.4.8", { throw IllegalStateException("the listing broke") }, { v250 })
        assertEquals(UpdateRunner.Outcome.Failed, failing.once())

        val restarted = runner("2.4.8", { null }, { v250 })
        val phase = restarted.state.value.phase
        assertIs<UpdatePhase.Failed>(phase)
        assertEquals("the listing broke", phase.reason)

        runner("2.4.8", { ReleaseLocation("2.5.0", listOf("https://example.test/r")) }, { v250 }).once()
        assertEquals(null, runner("2.5.0", { null }, { v250 }).state.value.target, "the version now running is no target")
    }

    @Test
    fun `no network is told apart from one host failing by the whole chain of causes`() {
        assertTrue(UpdateRunner.offline(IllegalStateException("wrapped", UnknownHostException("api.github.com"))))
        assertTrue(UpdateRunner.offline(java.io.IOException("x", java.net.ConnectException("Network is unreachable"))))
        assertTrue(UpdateRunner.offline(java.net.NoRouteToHostException()))
        assertEquals(false, UpdateRunner.offline(java.net.ConnectException("Connection refused")), "one host refusing is not offline")
        assertEquals(false, UpdateRunner.offline(java.io.IOException("HTTP 503")))
    }
}

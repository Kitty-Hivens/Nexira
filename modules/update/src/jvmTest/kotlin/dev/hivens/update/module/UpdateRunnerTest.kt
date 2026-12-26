package dev.hivens.update.module

import dev.hivens.http.HttpClientProvider
import dev.hivens.transfer.AdaptiveGate
import dev.hivens.transfer.HELD_GAP
import dev.hivens.transfer.TransferEngine
import dev.hivens.update.sets.GivenUp
import dev.hivens.update.sets.InstalledSet
import dev.hivens.update.sets.KEY_ALGORITHM
import dev.hivens.update.sets.Layer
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
import java.net.UnknownHostException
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
import kotlinx.coroutines.ExperimentalCoroutinesApi
import java.net.NoRouteToHostException
import kotlin.time.Duration.Companion.hours
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest

/** The update finds a release, makes its set from what changed, switches to it, and says what it does at every step. */
@OptIn(ExperimentalCoroutinesApi::class)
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
        val built = layers.map { (id, files) ->
            val entries = files.mapValues { (_, text) -> LayerFile(text.length.toLong(), sha(text.toByteArray())) }
            val blob = files.keys.sorted().joinToString("") { files.getValue(it) }.toByteArray()
            Layer(id, "$id-$version.layer", blob.size.toLong(), sha(blob), entries) to blob
        }
        val index = ReleaseIndex(version = version, platform = "linux-x64", layers = built.map { it.first })
        val bytes = index.encode()
        return mapOf(
            GitHubReleases.indexName("linux-x64") to bytes,
            "${GitHubReleases.indexName("linux-x64")}.sig" to SignedIndex.sign(bytes, "test", keys.private),
        ) + built.associate { (layer, blob) -> layer.asset to blob }
    }

    private val served = ArrayList<String>()

    /** The bytes of layers that went over the wire. */
    private var layerBytes = 0L
    private var ranges = true

    private fun engine(assets: () -> Map<String, ByteArray>): TransferEngine {
        val client = HttpClient(MockEngine { req ->
            val name = req.url.encodedPath.substringAfterLast('/')
            if (req.url.host == "down.test") return@MockEngine respond("down", HttpStatusCode.ServiceUnavailable)
            synchronized(served) { served += name }
            val body = assets()[name] ?: return@MockEngine respond("no", HttpStatusCode.NotFound)
            val range = req.headers[HttpHeaders.Range]?.takeIf { ranges }?.removePrefix("bytes=")?.split('-')
            val sent = if (range == null) body else body.copyOfRange(range[0].toInt(), range[1].toInt() + 1)
            if (name.endsWith(".layer")) synchronized(served) { layerBytes += sent.size }
            val length = HttpHeaders.ContentLength to listOf(sent.size.toString())
            if (range == null) {
                respond(ByteReadChannel(sent), HttpStatusCode.OK, headersOf(length))
            } else {
                respond(ByteReadChannel(sent), HttpStatusCode.PartialContent, headersOf(length, HttpHeaders.ContentRange to listOf("bytes ${range[0]}-${range[1]}/${body.size}")))
            }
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
        explain = { why -> "${why.cause} ${why.detail}" },
        tell = { back -> told += back; hasBoard },
    )

    /** What the person was told of updates given up on. */
    private val told = ArrayList<UpdatePhase.RolledBack>()
    private var hasBoard = true

    /** Leaves in [set] what the installed launcher does where the set exits with 1 before it is up. */
    private fun giveUp(set: InstalledSet) {
        set.dir.resolve(".starting").writeText("2")
        set.dir.resolve(".given-up").writeText("${GivenUp.Cause.Exited}\n1")
        val _ = store.rollback()
    }

    private fun at(version: String) = { ReleaseLocation(version, listOf("https://example.test/r")) }

    private val failed = UpdatePhase.RolledBack("2.5.1", "Exited 1")

    @Test
    fun `an update that did not start is told once and not switched to again`() = runBlocking {
        runner("2.4.8", at("2.5.0"), { v250 }).once()
        runner("2.5.0", at("2.5.1"), { v251 }).once()
        giveUp(store.current()!!)
        served.clear()

        for (start in 1..2) {
            val runner = runner("2.5.0", at("2.5.1"), { v251 })
            assertEquals(failed, runner.state.value.phase, "start $start says so before anything is asked")
            assertEquals(UpdateRunner.Outcome.Done, runner.once())
            assertEquals(failed, runner.state.value.phase)
            assertEquals("2.5.1", runner.state.value.target)
        }

        assertEquals("2.5.0", store.current()?.index?.version)
        assertTrue(served.isEmpty(), "it was fetched again: $served")
        assertEquals(listOf(failed), told.toList())
    }

    @Test
    fun `a first update that did not start is not ready either, though the pointer still names it`() = runBlocking {
        runner("2.4.8", at("2.5.1"), { v251 }).once()
        giveUp(store.current()!!)
        assertEquals("2.5.1", store.current()?.index?.version, "there was no set to go back to")

        val runner = runner("2.4.8", at("2.5.1"), { v251 })
        runner.once()

        assertEquals(failed, runner.state.value.phase)
    }

    @Test
    fun `where the person could not be told, the next chance tells`() = runBlocking {
        runner("2.4.8", at("2.5.1"), { v251 }).once()
        giveUp(store.current()!!)
        hasBoard = false
        val runner = runner("2.4.8", at("2.5.1"), { v251 })
        runner.once()
        hasBoard = true

        runner.tellOfGivenUp()
        runner.tellOfGivenUp()

        assertEquals(2, told.size, "once in vain and once heard")
    }

    @Test
    fun `one that did not start is ready again where the person asks for it, and told of again where it fails again`() = runBlocking {
        runner("2.4.8", at("2.5.0"), { v250 }).once()
        runner("2.5.0", at("2.5.1"), { v251 }).once()
        giveUp(store.current()!!)
        val runner = runner("2.5.0", at("2.5.1"), { v251 }, ask = true)
        runner.once()
        served.clear()

        runner.fetch()
        runner.once()

        assertEquals(UpdatePhase.Ready, runner.state.value.phase)
        assertEquals("2.5.1", store.current()?.index?.version)
        assertTrue(served.none { it.endsWith(".layer") }, "the set is there and nothing of it is fetched: $served")
        assertEquals(UpdatePhase.Ready, runner("2.5.0", at("2.5.1"), { v251 }).state.value.phase)

        giveUp(store.current()!!)
        runner("2.5.0", at("2.5.1"), { v251 }).once()
        assertEquals(listOf(failed, failed), told.toList())
    }

    @Test
    fun `one whose index did not check is made anew where the person asks for it`() = runBlocking {
        runner("2.4.8", at("2.5.1"), { v251 }).once()
        val broken = store.current()!!
        broken.dir.resolve("index.sig").writeText("cut")
        broken.dir.resolve(".given-up").writeText("${GivenUp.Cause.Refused}\nthe signature does not check")
        val runner = runner("2.4.8", at("2.5.1"), { v251 })

        runner.fetch()
        runner.once()

        assertEquals(UpdatePhase.Ready, runner.state.value.phase)
        assertTrue(store.current()!!.dir.resolve("index.sig").readText() != "cut", "the broken set was kept")
    }

    @Test
    fun `the version after one that did not start is made as any other`() = runBlocking {
        runner("2.4.8", at("2.5.0"), { v250 }).once()
        giveUp(store.current()!!)
        val runner = runner("2.4.8", at("2.5.1"), { v251 })

        assertEquals(UpdateRunner.Outcome.Done, runner.once())

        assertEquals(UpdatePhase.Ready, runner.state.value.phase)
        assertEquals("2.5.1", store.current()?.index?.version)
    }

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
    fun `of a layer that changed only the changed files come, from a host that serves ranges, and all of it from one that does not`() {
        val big = "x".repeat(HELD_GAP.toInt() + 1)
        val before = release("2.5.0", mapOf("app" to mapOf("lib/a.jar" to "one", "lib/b.jar" to big, "lib/c.jar" to "c")))
        val after = release("2.5.1", mapOf("app" to mapOf("lib/a.jar" to "three", "lib/b.jar" to big, "lib/c.jar" to "changed")))
        val whole = after.getValue("app-2.5.1.layer").size.toLong()
        for ((served, owed) in listOf(true to 12L, false to whole)) runBlocking {
            store.root.toFile().deleteRecursively()
            ranges = true
            runner("2.4.8", { ReleaseLocation("2.5.0", listOf("https://example.test/r")) }, { before }).once()
            ranges = served
            layerBytes = 0L
            val runner = runner("2.5.0", { ReleaseLocation("2.5.1", listOf("https://example.test/r")) }, { after })

            assertEquals(UpdateRunner.Outcome.Done, runner.once())

            val layer = runner.state.value.layers.single()
            assertEquals(owed, layer.size)
            assertEquals(owed, layer.done)
            assertTrue(layer.patch)
            assertTrue(layerBytes <= if (served) owed + 1 else 2 * whole, "$layerBytes bytes came")
            assertEquals(listOf("three", big, "changed"), listOf("a", "b", "c").map { store.current()!!.files.resolve("lib/$it.jar").readText() })
        }
    }

    @Test
    fun `the newest version running is up to date and fetches nothing`() = runBlocking {
        val runner = runner("2.5.0", { ReleaseLocation("2.5.0", listOf("https://example.test/r")) }, { v250 })
        runner.once()
        assertEquals(UpdatePhase.UpToDate, runner.state.value.phase)
        assertTrue(served.isEmpty())
    }

    @Test
    fun `a newer release with no build for this computer is told as one, by a launcher started again too`() = runBlocking {
        val location = { ReleaseLocation("2.6.0", bases = emptyList(), builtHere = false) }
        val runner = runner("2.5.0", location, { v250 })
        assertEquals(UpdateRunner.Outcome.Done, runner.once())
        assertEquals(UpdatePhase.NotBuiltHere to "2.6.0", runner.state.value.let { it.phase to it.target })
        assertEquals(UpdatePhase.NotBuiltHere to "2.6.0", runner("2.5.0", location, { v250 }).state.value.let { it.phase to it.target })
        assertEquals(UpdatePhase.Checking, runner("2.6.0", location, { v250 }).state.value.phase, "it runs that very version now")
        assertTrue(served.isEmpty())
    }

    @Test
    fun `no network at all is waited out rather than counted as a failure`() = runBlocking {
        val runner = runner("2.4.8", { throw UnknownHostException("api.github.com") }, { v250 })
        assertEquals(UpdateRunner.Outcome.Offline, runner.once())
        assertEquals(UpdatePhase.WaitingForNetwork, runner.state.value.phase)
    }

    /** Where a name resolves and nothing can be reached, it asked again with no pause at all. */
    @Test
    fun `a network that reaches nothing is asked again ever later`() = runTest {
        var asked = 0
        val runner = runner("2.5.0", { asked++; throw NoRouteToHostException("blocked") }, { emptyMap() })
        val running = launch { runner.run() }
        advanceTimeBy(1.hours)
        running.cancel()
        assertTrue(asked in 3..7, "asked $asked times in an hour")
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
}

package dev.hivens.transfer

import dev.hivens.http.HttpClientProvider
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondRedirect
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.utils.io.ByteReadChannel
import kotlinx.coroutines.test.runTest
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TransferEngineTest {

    private val temps = mutableListOf<Path>()

    @AfterTest
    fun cleanup() = temps.forEach { it.toFile().deleteRecursively() }

    private fun tempDir(name: String) = Files.createTempDirectory(name).also { temps.add(it) }

    /**
     * A hundred bytes, distinct per position, so a file assembled out of order or
     * out of two versions is caught by content and not merely by length.
     */
    private val payload = ByteArray(100) { (it * 7 % 251).toByte() }
    private val payloadSha1 = Digest(DigestAlgorithm.SHA1, DigestAlgorithm.SHA1.of(payload))

    /**
     * A host with the range semantics a static server has, plus knobs for the
     * failures worth reproducing: a busy period, a forced status, a body that ends
     * short of its declared length, and no range support at all.
     *
     * [cutRangeAt] cuts the body of the request starting at that offset, and the
     * host answers nothing after that, which is what makes a multi-block test
     * deterministic: the blocks before the broken one land, and the transfer dies
     * there however it retries.
     *
     * [maxPerResponse] cuts every body after that many bytes, the line that is
     * merely terrible: it never goes quiet, it just never finishes a response.
     */
    private class Host(val body: ByteArray) {
        var ignoreRanges = false

        /**
         * Status for a request that carries a Range, while a plain one is served
         * normally. CurseForge's edge CDN answers `bytes=0-0` with 404 and the same
         * URL without a Range with a redirect to a host that has the file.
         */
        var rangeStatus: HttpStatusCode? = null
        var forced: HttpStatusCode? = null

        /** Where a request without a Range is sent on to. */
        var sendsTo: String? = null
        var failNext = 0
        var truncateNext = 0
        var cutRangeAt: Long? = null
        var maxPerResponse: Int? = null

        /** Where [maxPerResponse] stops applying: ranges from here on are served whole. */
        var cutBelow: Long = Long.MAX_VALUE
        var dark = false
        /** Response validator, as a static host sends for a file it may republish. */
        var etag: String? = null
        val ranges = mutableListOf<String?>()
        var bodies = 0
    }

    private fun engineOf(hosts: Map<String, Host>) = MockEngine { req ->
        val host = hosts[req.url.toString()]
            ?: return@MockEngine respond("no such url", HttpStatusCode.NotFound)
        val rangeHeader = req.headers[HttpHeaders.Range]
        synchronized(host) { host.ranges += rangeHeader }
        host.forced?.let { return@MockEngine respond("forced", it) }
        if (host.dark) return@MockEngine respond("gone", HttpStatusCode.ServiceUnavailable)
        host.rangeStatus?.let { if (rangeHeader != null) return@MockEngine respond("no ranges here", it) }
        host.sendsTo?.let { return@MockEngine respondRedirect(it) }
        if (host.failNext > 0) {
            host.failNext--
            return@MockEngine respond("busy", HttpStatusCode.ServiceUnavailable)
        }
        val range = rangeHeader?.removePrefix("bytes=")?.let { spec ->
            val from = spec.substringBefore('-').toLong()
            val to = spec.substringAfter('-').takeIf { it.isNotBlank() }?.toLong() ?: (host.body.size - 1L)
            from..to
        }
        if (range == null || host.ignoreRanges) {
            // No range in play, so the offset form of the cut never matches.
            return@MockEngine serve(host, host.body, HttpStatusCode.OK, null, host.takeTruncation(-1L, host.body.size), 0L)
        }
        if (range.first >= host.body.size) {
            return@MockEngine respond("", HttpStatusCode.RequestedRangeNotSatisfiable)
        }
        val last = minOf(range.last, host.body.size - 1L)
        val slice = host.body.copyOfRange(range.first.toInt(), last.toInt() + 1)
        serve(
            host,
            slice,
            HttpStatusCode.PartialContent,
            "bytes ${range.first}-$last/${host.body.size}",
            host.takeTruncation(range.first, slice.size),
            range.first,
        )
    }

    /**
     * Whether this response is the one to cut. The counter form is consumed here,
     * so a count of one cuts exactly one body; the offset form is not, so the same
     * block breaks on every attempt.
     *
     * A body of one byte is never a candidate: half of it is nothing, and spending
     * the counter on the plan's one-byte probe would leave every block intact and
     * quietly turn a cut-block test into a happy-path one.
     */
    private fun Host.takeTruncation(rangeStart: Long, size: Int): Boolean {
        if (size <= 1) return false
        cutRangeAt?.let { at -> return (at == rangeStart).also { if (it) dark = true } }
        if (truncateNext > 0) {
            truncateNext--
            return true
        }
        return false
    }

    /**
     * Answers with [bytes], or -- when [cut] -- with half of them while still
     * declaring the full length. That is what a cut transfer looks like from the
     * client side: the length was promised and the body stopped short of it.
     */
    private fun MockRequestHandleScope.serve(
        host: Host,
        bytes: ByteArray,
        status: HttpStatusCode,
        contentRange: String?,
        cut: Boolean,
        from: Long,
    ): HttpResponseData {
        synchronized(host) { host.bodies++ }
        val cutTo = host.maxPerResponse?.takeIf { bytes.size > 1 && it < bytes.size && from < host.cutBelow }
        val sent = when {
            cut && bytes.size > 1 -> bytes.copyOfRange(0, bytes.size / 2)
            cutTo != null -> bytes.copyOfRange(0, cutTo)
            else -> bytes
        }
        val headers = buildList {
            add(HttpHeaders.ContentLength to listOf(bytes.size.toString()))
            contentRange?.let { add(HttpHeaders.ContentRange to listOf(it)) }
            host.etag?.let { add(HttpHeaders.ETag to listOf(it)) }
        }
        return respond(ByteReadChannel(sent), status, headersOf(*headers.toTypedArray()))
    }

    /**
     * Blocks of sixteen bytes over a thirty-two byte threshold, so the hundred-byte
     * payload is a seven-block parallel transfer. The shipped defaults are
     * megabytes; the behaviour is the same at either scale and this keeps the
     * fixtures readable.
     */
    private fun engine(
        hosts: Map<String, Host>,
        blockSize: Int = 16,
        threshold: Long = 32L,
        blocksInFlight: Int = 4,
    ): TransferEngine {
        val client = HttpClient(engineOf(hosts))
        return TransferEngine(
            http = HttpClientProvider { client },
            gate = AdaptiveGate(initial = 4, min = 1, max = 4),
            blockSize = blockSize,
            parallelThreshold = threshold,
            backoffMs = listOf(0L, 0L, 0L),
            blocksInFlight = blocksInFlight,
        )
    }

    /** Single-request mode: a threshold no fixture reaches. */
    private fun streaming(hosts: Map<String, Host>) = engine(hosts, threshold = 1_000L)

    private fun partialOf(dest: Path): Path = dest.resolveSibling("${dest.fileName}.part")
    private fun journalOf(dest: Path): Path = dest.resolveSibling("${dest.fileName}.part.state")

    // ── whole-body transfers ──────────────────────────────────────────────────

    /**
     * The shape CurseForge's edge CDN has: a ranged request is refused outright
     * while the object is served whole to anyone who does not ask for a range.
     *
     * The probe asks with `bytes=0-0`, so a transfer over the parallel threshold
     * used to read that refusal as the object being absent and fail the whole
     * fetch. It is a claim about ranges, not about the file, and the plain GET is
     * what settles which.
     */
    @Test
    fun `a host that refuses ranges outright still gets the file streamed`() = runTest {
        val dir = tempDir("xfer-range-refused")
        val dest = dir.resolve("big.bin")
        val host = Host(payload).apply { rangeStatus = HttpStatusCode.NotFound }

        // Over the threshold, so this starts as a block transfer and has to demote.
        val moved = engine(mapOf(URL to host)).fetch(Transfer(URL, dest, payloadSha1, payload.size.toLong()))

        assertContentEquals(payload, Files.readAllBytes(dest))
        assertEquals(payload.size.toLong(), moved)
        assertTrue(host.ranges.any { it != null }, "the probe did ask for a range first")
        assertTrue(host.ranges.any { it == null }, "and the retry asked without one")
    }

    /**
     * The other half of the same status: when the object really is gone, both the
     * ranged probe and the plain GET say so, and the transfer fails with that
     * answer rather than looping over a demotion.
     */
    /** A small file is one request, so its prefix is the only thing a range is ever asked for with. */
    @Test
    fun `a prefix on a host that refuses ranges is dropped and the file streamed`() = runTest {
        val dest = tempDir("xfer-prefix-refused").resolve("mod.jar")
        val host = Host(payload).apply { rangeStatus = HttpStatusCode.NotFound }
        Files.write(partialOf(dest), payload.copyOf(40))

        streaming(mapOf(URL to host)).fetch(Transfer(URL, dest, payloadSha1, payload.size.toLong()))

        assertContentEquals(payload, Files.readAllBytes(dest))
        assertEquals(listOf<String?>("bytes=40-", null), host.ranges)
    }

    /** A large file streamed from such a host and cut leaves a journal, which is trusted without a probe. */
    @Test
    fun `blocks left by a stream on a host that refuses ranges give way to the whole file`() = runTest {
        val dest = tempDir("xfer-journal-refused").resolve("big.bin")
        val host = Host(payload).apply { rangeStatus = HttpStatusCode.NotFound; truncateNext = 1 }

        engine(mapOf(URL to host)).fetch(Transfer(URL, dest, payloadSha1, payload.size.toLong()))

        assertContentEquals(payload, Files.readAllBytes(dest))
    }

    /** It never finishes a body and takes no range, so nothing of what arrives can be kept. */
    @Test
    fun `a host that refuses ranges on a line that always cuts is given up on`() = runTest {
        for (threshold in listOf(32L, 1_000L)) {
            val dest = tempDir("xfer-refused-cut").resolve("mod.jar")
            val host = Host(payload).apply { rangeStatus = HttpStatusCode.NotFound; maxPerResponse = 60 }

            val failed = runCatching { engine(mapOf(URL to host), threshold = threshold).fetch(Transfer(URL, dest, payloadSha1, payload.size.toLong())) }

            assertTrue(failed.isFailure)
            assertTrue(host.ranges.size <= 5, "asked ${host.ranges.size} times at the threshold $threshold")
        }
    }

    /** CurseForge's edge: it refuses ranges and sends on to a host that has the file and takes them. */
    @Test
    fun `a stream that was sent on is resumed where it was sent`() = runTest {
        val dest = tempDir("xfer-sent-on").resolve("mod.jar")
        val edge = Host(payload).apply { rangeStatus = HttpStatusCode.NotFound; sendsTo = MIRROR }
        val files = Host(payload).apply { maxPerResponse = 30 }
        Files.write(partialOf(dest), payload.copyOf(10))

        streaming(mapOf(URL to edge, MIRROR to files)).fetch(Transfer(URL, dest, payloadSha1, payload.size.toLong()))

        assertContentEquals(payload, Files.readAllBytes(dest))
        assertEquals(listOf<String?>("bytes=10-", null), edge.ranges)
        assertEquals(listOf<String?>(null, "bytes=30-", "bytes=60-", "bytes=90-"), files.ranges)
    }

    @Test
    fun `a stream cut before anything was refused loses nothing of what it brought`() = runTest {
        val dest = tempDir("xfer-sent-on-first").resolve("mod.jar")
        val edge = Host(payload).apply { rangeStatus = HttpStatusCode.NotFound; sendsTo = MIRROR }
        val files = Host(payload).apply { maxPerResponse = 40 }

        streaming(mapOf(URL to edge, MIRROR to files)).fetch(Transfer(URL, dest, payloadSha1, payload.size.toLong()))

        assertContentEquals(payload, Files.readAllBytes(dest))
        assertEquals(listOf<String?>(null, "bytes=40-"), edge.ranges)
        assertEquals(listOf<String?>(null, "bytes=40-", "bytes=80-"), files.ranges)
    }

    @Test
    fun `what a header was meant for alone is not asked of the host it was sent on to`() = runTest {
        val dest = tempDir("xfer-sent-on-headers").resolve("mod.jar")
        val edge = Host(payload).apply { rangeStatus = HttpStatusCode.NotFound; sendsTo = MIRROR }
        val files = Host(payload).apply { maxPerResponse = 30 }

        val failed = runCatching {
            streaming(mapOf(URL to edge, MIRROR to files)).fetch(Transfer(URL, dest, payloadSha1, payload.size.toLong(), headers = mapOf("X-Key" to "k")))
        }

        assertTrue(failed.isFailure)
        assertTrue(files.ranges.all { it == null })
    }

    /** The host may be closed for a while, and what was fetched before is good when it opens again. */
    @Test
    fun `blocks on disk outlive a refusal that is of the file and not of the range`() = runTest {
        val dest = tempDir("xfer-forbidden").resolve("big.bin")
        val host = Host(payload).apply { cutRangeAt = 48L }
        val transfer = Transfer(URL, dest, payloadSha1, payload.size.toLong())
        assertTrue(runCatching { engine(mapOf(URL to host), blocksInFlight = 1).fetch(transfer) }.isFailure)
        host.apply { cutRangeAt = null; dark = false; forced = HttpStatusCode.Forbidden }
        assertTrue(runCatching { engine(mapOf(URL to host)).fetch(transfer) }.isFailure)
        assertTrue(Files.exists(partialOf(dest)) && Files.exists(journalOf(dest)))

        host.apply { forced = null; ranges.clear() }
        engine(mapOf(URL to host)).fetch(transfer)
        assertContentEquals(payload, Files.readAllBytes(dest))
        assertFalse("bytes=0-15" in host.ranges, "a block that was on disk was asked for again")
    }

    @Test
    fun `a source without the file gives way to the next`() = runTest {
        val dest = tempDir("xfer-mirror-404").resolve("a.bin")
        val gone = Host(payload).apply { forced = HttpStatusCode.NotFound }

        streaming(mapOf(URL to gone, MIRROR to Host(payload))).fetch(Transfer(URL, dest, payloadSha1, payload.size.toLong(), mirrors = listOf(MIRROR)))

        assertContentEquals(payload, Files.readAllBytes(dest))
        assertEquals(1, gone.ranges.size)
    }

    /** The prefix is of a file the host no longer has: the plain request says so. */
    @Test
    fun `a prefix of a file that is gone still fails`() = runTest {
        val dest = tempDir("xfer-prefix-gone").resolve("gone.jar")
        val host = Host(payload).apply { forced = HttpStatusCode.NotFound }
        Files.write(partialOf(dest), payload.copyOf(40))

        val failed = runCatching { streaming(mapOf(URL to host)).fetch(Transfer(URL, dest, payloadSha1, payload.size.toLong())) }

        assertTrue(failed.isFailure)
        assertEquals(listOf<String?>("bytes=40-", null), host.ranges)
    }

    @Test
    fun `a file that is genuinely absent still fails`() = runTest {
        val dir = tempDir("xfer-really-404")
        val dest = dir.resolve("gone.bin")
        val host = Host(payload).apply { forced = HttpStatusCode.NotFound }

        val failure = runCatching {
            engine(mapOf(URL to host)).fetch(Transfer(URL, dest, payloadSha1, payload.size.toLong()))
        }

        assertTrue(failure.isFailure, "a missing object must not be reported as fetched")
        assertFalse(Files.exists(dest))
    }

    @Test
    fun `a file lands and verifies`() = runTest {
        val dir = tempDir("xfer-basic")
        val dest = dir.resolve("a.bin")
        val host = Host(payload)

        val moved = streaming(mapOf(URL to host)).fetch(Transfer(URL, dest, payloadSha1, payload.size.toLong()))

        assertContentEquals(payload, Files.readAllBytes(dest))
        assertEquals(payload.size.toLong(), moved)
    }

    @Test
    fun `a body that does not match its digest is never committed`() = runTest {
        val dir = tempDir("xfer-mismatch")
        val dest = dir.resolve("a.bin")
        val host = Host(payload)
        val wrong = Digest(DigestAlgorithm.SHA1, "0".repeat(40))

        val failed = runCatching {
            streaming(mapOf(URL to host)).fetch(Transfer(URL, dest, wrong, payload.size.toLong()))
        }

        assertTrue(failed.isFailure, "a mismatching body was accepted")
        assertFalse(Files.exists(dest), "bad bytes were committed to the destination")
        assertFalse(Files.exists(partialOf(dest)), "the bad partial was left behind")
        // Once, not once per attempt: a manifest pinning the wrong hash must not
        // cost a full re-download three times over.
        assertEquals(2, host.bodies, "the mismatch was retried the wrong number of times")
    }

    @Test
    fun `a prefix is continued when a digest can vouch for the result`() = runTest {
        val dir = tempDir("xfer-resume")
        val dest = dir.resolve("a.bin")
        Files.write(partialOf(dest), payload.copyOfRange(0, 40))
        val host = Host(payload)

        streaming(mapOf(URL to host)).fetch(Transfer(URL, dest, payloadSha1, payload.size.toLong()))

        assertContentEquals(payload, Files.readAllBytes(dest))
        assertEquals(listOf<String?>("bytes=40-"), host.ranges, "the transfer did not continue from the partial")
    }

    @Test
    fun `a prefix is thrown away when nothing could vouch for the result`() = runTest {
        val dir = tempDir("xfer-noverify")
        val dest = dir.resolve("a.bin")
        // Bytes from some earlier, different object. Appended, they would produce a
        // file of exactly the right length and entirely wrong content, and with no
        // digest pinned there is nothing downstream that would notice.
        Files.write(partialOf(dest), ByteArray(40) { 0xAB.toByte() })
        val host = Host(payload)

        streaming(mapOf(URL to host)).fetch(Transfer(URL, dest, expect = null, size = payload.size.toLong()))

        assertContentEquals(payload, Files.readAllBytes(dest))
        assertEquals(listOf<String?>(null), host.ranges, "an unverifiable prefix was resumed")
    }

    @Test
    fun `a partial past the end of the object is dropped instead of failing forever`() = runTest {
        val dir = tempDir("xfer-416")
        val dest = dir.resolve("a.bin")
        // A transfer that reached the last byte and never got committed: the offset
        // is at the end, so the host has nothing left to send and answers 416 --
        // and goes on answering it for as long as the partial decides the offset.
        Files.write(partialOf(dest), payload + "TRAILING".toByteArray())
        val host = Host(payload)

        streaming(mapOf(URL to host)).fetch(Transfer(URL, dest, payloadSha1, payload.size.toLong()))

        assertContentEquals(payload, Files.readAllBytes(dest))
        assertFalse(Files.exists(partialOf(dest)))
    }

    @Test
    fun `a host that ignores ranges restarts the transfer instead of appending`() = runTest {
        val dir = tempDir("xfer-norange")
        val dest = dir.resolve("a.bin")
        Files.write(partialOf(dest), payload.copyOfRange(0, 40))
        val host = Host(payload).apply { ignoreRanges = true }

        streaming(mapOf(URL to host)).fetch(Transfer(URL, dest, payloadSha1, payload.size.toLong()))

        assertContentEquals(payload, Files.readAllBytes(dest))
    }

    @Test
    fun `a body that ends early is retried`() = runTest {
        val dir = tempDir("xfer-cut")
        val dest = dir.resolve("a.bin")
        val host = Host(payload).apply { truncateNext = 1 }

        streaming(mapOf(URL to host)).fetch(Transfer(URL, dest, payloadSha1, payload.size.toLong()))

        assertContentEquals(payload, Files.readAllBytes(dest))
        assertEquals(2, host.bodies, "the cut body was not retried exactly once")
    }

    /**
     * The shape of a JDK archive: no digest pinned, no size known up front, one
     * plain GET that the line cuts partway through.
     *
     * What lands is a streamed prefix plus the blocks fetched after it, and nothing
     * downstream compares that file to anything but an unpack. The bytes have to be
     * right here, so the prefix is kept only up to a block boundary and the rest is
     * asked for from exactly that offset.
     */
    @Test
    fun `an unpinned archive of unknown size cut mid-stream is finished from its last whole block`() = runTest {
        val dir = tempDir("xfer-archive-cut")
        val dest = dir.resolve("jdk.zip")
        val host = Host(payload).apply { truncateNext = 1 }

        engine(mapOf(URL to host), blocksInFlight = 1)
            .fetch(Transfer(URL, dest, expect = null, size = -1L, skip = SkipIfPresent.Never))

        assertContentEquals(payload, Files.readAllBytes(dest), "the prefix and the blocks did not make the object")
        // Fifty of the hundred bytes arrived: three whole blocks of sixteen are kept
        // and the transfer asks for everything from byte 48, nothing before it.
        assertEquals(
            listOf<String?>(null, "bytes=0-0", "bytes=48-63", "bytes=64-79", "bytes=80-95", "bytes=96-99"),
            host.ranges,
        )
        assertFalse(Files.exists(partialOf(dest)))
        assertFalse(Files.exists(journalOf(dest)), "the journal outlived the transfer")
    }

    /**
     * A line that never goes quiet and never finishes a response: every body stops
     * after five bytes. Three attempts counted regardless of what they moved used to
     * give up on it at once. Every attempt here moves bytes, so the budget is never
     * spent, and each one asks for what is still missing.
     */
    @Test
    fun `a line that cuts every response short still delivers the file, streamed or in blocks`() = runTest {
        listOf(streaming(mapOf(URL to Host(payload).apply { maxPerResponse = 5 })), engine(mapOf(URL to Host(payload).apply { maxPerResponse = 5 }), blocksInFlight = 1))
            .forEachIndexed { i, engine ->
                val dest = tempDir("xfer-terrible-$i").resolve("a.bin")
                engine.fetch(Transfer(URL, dest, payloadSha1, payload.size.toLong()))
                assertContentEquals(payload, Files.readAllBytes(dest))
            }
    }

    /**
     * A stream that cannot be resumed, no digest pinned and too small for blocks, throws away what each attempt
     * brought: a line that cuts it every time spends the budget and fails instead of being asked forever.
     */
    @Test
    fun `a stream that cannot be resumed and is cut every time is given up on`() = runTest {
        val host = Host(payload).apply { maxPerResponse = 5 }
        val dest = tempDir("xfer-unresumable").resolve("a.bin")
        val failed = runCatching { streaming(mapOf(URL to host)).fetch(Transfer(URL, dest, expect = null, size = payload.size.toLong())) }
        assertTrue(failed.isFailure)
        assertEquals(TransferEngine.DEFAULT_ATTEMPTS, host.bodies, "a stream that kept nothing was asked more than the budget")
    }

    /** A host that answers nothing at all spends the budget and fails, rather than being asked forever. */
    @Test
    fun `a host that sends nothing is given up on after the attempts`() = runTest {
        val host = Host(payload).apply { forced = HttpStatusCode.ServiceUnavailable }
        val dest = tempDir("xfer-silent").resolve("a.bin")
        val failed = runCatching { streaming(mapOf(URL to host)).fetch(Transfer(URL, dest, payloadSha1, payload.size.toLong())) }
        assertTrue(failed.isFailure)
        assertEquals(TransferEngine.DEFAULT_ATTEMPTS, host.ranges.size, "a host that sent nothing was asked more than the budget")
    }

    // ── blocked transfers ─────────────────────────────────────────────────────

    @Test
    fun `a large file is fetched as blocks and assembled correctly`() = runTest {
        val dir = tempDir("xfer-blocks")
        val dest = dir.resolve("big.bin")
        val host = Host(payload)

        engine(mapOf(URL to host)).fetch(Transfer(URL, dest, payloadSha1, payload.size.toLong()))

        assertContentEquals(payload, Files.readAllBytes(dest), "the blocks were assembled wrong")
        assertEquals(1 + 7, host.ranges.size, "unexpected request count for a seven-block object")
        assertEquals("bytes=0-0", host.ranges.first(), "the plan was not opened with a probe")
        assertTrue(host.ranges.all { it != null }, "a block was fetched without a range")
        assertFalse(Files.exists(journalOf(dest)), "the journal outlived the transfer")
    }

    @Test
    fun `a cut block costs only itself`() = runTest {
        val dir = tempDir("xfer-block-cut")
        val dest = dir.resolve("big.bin")
        val host = Host(payload).apply { truncateNext = 1 }

        engine(mapOf(URL to host), blocksInFlight = 1)
            .fetch(Transfer(URL, dest, payloadSha1, payload.size.toLong()))

        assertContentEquals(payload, Files.readAllBytes(dest))
        // Probe, seven blocks, and one repeat of the block that was cut.
        assertEquals(1 + 7 + 1, host.ranges.size, "a cut block cost more than itself")
    }

    @Test
    fun `a transfer that dies resumes from its journal and asks only for the rest`() = runTest {
        val dir = tempDir("xfer-journal")
        val dest = dir.resolve("big.bin")
        val transfer = Transfer(URL, dest, payloadSha1, payload.size.toLong())

        // The fourth block breaks and the host goes dark; the three before it land.
        val dying = Host(payload).apply { cutRangeAt = 48L }
        val died = runCatching { engine(mapOf(URL to dying), blocksInFlight = 1).fetch(transfer) }
        assertTrue(died.isFailure, "the transfer was expected to fail")
        assertTrue(Files.exists(journalOf(dest)), "nothing was written down to resume from")
        assertTrue(Files.exists(partialOf(dest)), "the partial was discarded")

        // A fresh engine, the way a relaunch builds one, against a working host.
        val healthy = Host(payload)
        engine(mapOf(URL to healthy), blocksInFlight = 1).fetch(transfer)

        assertContentEquals(payload, Files.readAllBytes(dest))
        assertEquals(
            4, healthy.ranges.size,
            "the second run should have fetched the four missing blocks, asked for ${healthy.ranges}",
        )
        assertFalse(healthy.ranges.contains("bytes=0-0"), "a journal that applies does not need a fresh probe")
    }

    @Test
    fun `a journal describing a different object is discarded`() = runTest {
        val dir = tempDir("xfer-stale-journal")
        val dest = dir.resolve("big.bin")
        val other = ByteArray(100) { 0x5A }
        val otherSha1 = Digest(DigestAlgorithm.SHA1, DigestAlgorithm.SHA1.of(other))

        // A partial plus journal left by a build where this path held other bytes.
        val stale = Host(other).apply { cutRangeAt = 48L }
        val _ = runCatching {
            engine(mapOf(URL to stale), blocksInFlight = 1).fetch(Transfer(URL, dest, otherSha1, other.size.toLong()))
        }
        assertTrue(Files.exists(journalOf(dest)), "the fixture did not leave a journal to go stale")

        engine(mapOf(URL to Host(payload)), blocksInFlight = 1)
            .fetch(Transfer(URL, dest, payloadSha1, payload.size.toLong()))

        assertContentEquals(payload, Files.readAllBytes(dest), "bytes from two versions were mixed")
    }

    /** The blocks before the cut were called done and stood in the file as zeros. */
    @Test
    fun `a journal whose partial is gone is not taken up from, where no digest would notice`() = runTest {
        val dest = tempDir("xfer-lonely-journal").resolve("jdk.tar.gz")
        val transfer = Transfer(URL, dest, expect = null, size = payload.size.toLong())
        val dying = Host(payload).apply { cutRangeAt = 48L }
        assertTrue(runCatching { engine(mapOf(URL to dying), blocksInFlight = 1).fetch(transfer) }.isFailure)
        assertTrue(Files.exists(journalOf(dest)))
        Files.delete(partialOf(dest))

        engine(mapOf(URL to Host(payload)), blocksInFlight = 1).fetch(transfer)

        assertContentEquals(payload, Files.readAllBytes(dest))
    }

    @Test
    fun `an unpinned object republished under the same name is not resumed into`() = runTest {
        val dir = tempDir("xfer-revalidate")
        val dest = dir.resolve("tool.bin")
        // No digest, which is what a rolling release URL gets fetched with: there is
        // no published hash to pin, so nothing downstream can catch a mixture.
        val transfer = Transfer(URL, dest, expect = null, size = payload.size.toLong())

        val first = Host(payload).apply { etag = "v1"; cutRangeAt = 48L }
        val died = runCatching { engine(mapOf(URL to first), blocksInFlight = 1).fetch(transfer) }
        assertTrue(died.isFailure, "the transfer was expected to fail")
        assertTrue(Files.exists(journalOf(dest)), "nothing was written down to resume from")

        // The host republished: same name, same length, different bytes, new validator.
        val republished = ByteArray(payload.size) { (it * 11 % 251 + 3).toByte() }
        val second = Host(republished).apply { etag = "v2" }
        engine(mapOf(URL to second), blocksInFlight = 1).fetch(transfer)

        assertContentEquals(
            republished, Files.readAllBytes(dest),
            "blocks from the old object were kept, so the file is a mixture of two versions",
        )
        assertTrue(second.ranges.contains("bytes=0-0"), "the second run should have revalidated before resuming")
    }

    @Test
    fun `an unpinned object that has not changed is still resumed`() = runTest {
        val dir = tempDir("xfer-revalidate-ok")
        val dest = dir.resolve("tool.bin")
        val transfer = Transfer(URL, dest, expect = null, size = payload.size.toLong())

        val first = Host(payload).apply { etag = "v1"; cutRangeAt = 48L }
        val _ = runCatching { engine(mapOf(URL to first), blocksInFlight = 1).fetch(transfer) }
        assertTrue(Files.exists(journalOf(dest)), "the fixture did not leave a journal")

        val same = Host(payload).apply { etag = "v1" }
        engine(mapOf(URL to same), blocksInFlight = 1).fetch(transfer)

        assertContentEquals(payload, Files.readAllBytes(dest))
        val blockRanges = same.ranges.filterNotNull().filter { it != "bytes=0-0" }
        assertEquals(
            4, blockRanges.size,
            "an unchanged object should still cost only its missing blocks, asked for ${same.ranges}",
        )
    }

    /**
     * Three blocks land at once and the first is cut every time. The partial is as long as its last block from the
     * first attempt on, so its length says nothing of the bytes the first one still gains.
     */
    @Test
    fun `a block that comes in crumbs behind the others that landed is not given up on`() = runTest {
        val dest = tempDir("xfer-crumbs").resolve("big.bin")
        val host = Host(payload).apply { maxPerResponse = 2; cutBelow = 16L }

        engine(mapOf(URL to host)).fetch(Transfer(URL, dest, payloadSha1, payload.size.toLong()))

        assertContentEquals(payload, Files.readAllBytes(dest))
    }

    // ── objects held in part ──────────────────────────────────────────────────

    /** 300 KB whose middle 100 KB, and 1000 bytes at the start, are on disk: two ranges are missing. */
    private val large = ByteArray(300_000) { (it * 31 % 253).toByte() }
    private val largeSha1 = Digest(DigestAlgorithm.SHA1, DigestAlgorithm.SHA1.of(large))

    private fun heldOf(dir: Path): List<HeldPart> = listOf(0 to 1_000, 100_000 to 100_000).map { (offset, size) ->
        val file = dir.resolve("held-$offset")
        Files.write(file, large.copyOfRange(offset, offset + size))
        HeldPart(offset.toLong(), size.toLong(), file)
    }

    private fun coarse(hosts: Map<String, Host>) = engine(hosts, blockSize = 1 shl 20, threshold = 1L shl 30)

    @Test
    fun `only the parts that are not on disk are fetched`() = runTest {
        val dir = tempDir("xfer-held")
        val dest = dir.resolve("big.bin")
        val host = Host(large)
        var last = 0L to 0L

        val moved = coarse(mapOf(URL to host)).fetch(Transfer(URL, dest, largeSha1, large.size.toLong(), held = heldOf(dir))) { done, total -> last = done to total }

        assertContentEquals(large, Files.readAllBytes(dest))
        assertEquals(setOf<String?>("bytes=0-0", "bytes=1000-99999", "bytes=200000-299999"), host.ranges.toSet())
        assertEquals(199_000L, moved)
        assertEquals(199_000L to 199_000L, last, "the progress counts what comes over the network")
    }

    @Test
    fun `a range longer than a block is fetched in blocks`() = runTest {
        val dir = tempDir("xfer-held-blocks")
        val dest = dir.resolve("big.bin")
        val host = Host(large)

        engine(mapOf(URL to host), blockSize = 60_000, threshold = 1L shl 30).fetch(Transfer(URL, dest, largeSha1, large.size.toLong(), held = heldOf(dir)))

        assertContentEquals(large, Files.readAllBytes(dest))
        assertEquals(setOf<String?>("bytes=0-0", "bytes=1000-60999", "bytes=61000-99999", "bytes=200000-259999", "bytes=260000-299999"), host.ranges.toSet())
    }

    @Test
    fun `an object held whole asks the host for nothing`() = runTest {
        val dir = tempDir("xfer-held-whole")
        val dest = dir.resolve("a.bin")
        val file = dir.resolve("held").also { Files.write(it, payload) }
        val host = Host(payload)

        val moved = coarse(mapOf(URL to host)).fetch(Transfer(URL, dest, payloadSha1, 100L, held = listOf(HeldPart(0L, 100L, file))))

        assertContentEquals(payload, Files.readAllBytes(dest))
        assertEquals(0L, moved)
        assertTrue(host.ranges.isEmpty(), "asked for ${host.ranges}")
    }

    @Test
    fun `a held part that is damaged or gone costs the whole object and not the transfer`() = runTest {
        for (gone in listOf(false, true)) {
            val dir = tempDir("xfer-held-damaged")
            val dest = dir.resolve("big.bin")
            val held = heldOf(dir)
            if (gone) Files.delete(held[1].file) else Files.write(held[1].file, ByteArray(100_000))
            val host = Host(large)

            coarse(mapOf(URL to host)).fetch(Transfer(URL, dest, largeSha1, large.size.toLong(), held = held))

            assertContentEquals(large, Files.readAllBytes(dest))
        }
    }

    @Test
    fun `a host without ranges sends the whole object, and the progress says so`() = runTest {
        val dir = tempDir("xfer-held-norange")
        val dest = dir.resolve("big.bin")
        val host = Host(large).apply { ignoreRanges = true }
        var last = 0L to 0L

        coarse(mapOf(URL to host)).fetch(Transfer(URL, dest, largeSha1, large.size.toLong(), held = heldOf(dir))) { done, total -> last = done to total }

        assertContentEquals(large, Files.readAllBytes(dest))
        assertEquals(300_000L to 300_000L, last)
    }

    @Test
    fun `a transfer of missing parts that died asks the next time only for what did not land`() = runTest {
        val dir = tempDir("xfer-held-resume")
        val dest = dir.resolve("big.bin")
        val transfer = Transfer(URL, dest, largeSha1, large.size.toLong(), held = heldOf(dir))
        val dying = Host(large).apply { cutRangeAt = 200_000L }
        val oneByOne = { host: Host -> engine(mapOf(URL to host), blockSize = 1 shl 20, threshold = 1L shl 30, blocksInFlight = 1) }
        assertTrue(runCatching { oneByOne(dying).fetch(transfer) }.isFailure)

        val healthy = Host(large)
        oneByOne(healthy).fetch(transfer)

        assertContentEquals(large, Files.readAllBytes(dest))
        assertEquals(listOf<String?>("bytes=200000-299999"), healthy.ranges)
    }

    @Test
    fun `a short held part between two missing ones is fetched with them`() {
        val file = Path.of("held")
        val kib = 1024L
        assertEquals(listOf(0L until 1000 * kib), rangesOwed(1000 * kib, emptyList()))
        assertEquals(listOf(0L until 1000 * kib), rangesOwed(1000 * kib, listOf(HeldPart(100 * kib, 64 * kib, file))))
        assertEquals(
            listOf(0L until 100 * kib, 165 * kib until 1000 * kib),
            rangesOwed(1000 * kib, listOf(HeldPart(100 * kib, 65 * kib, file))),
        )
        assertEquals(
            listOf(10 * kib until 990 * kib),
            rangesOwed(1000 * kib, listOf(HeldPart(990 * kib, 10 * kib, file), HeldPart(0L, 10 * kib, file))),
            "a short part at either end is never fetched",
        )
        assertEquals(emptyList(), rangesOwed(20L, listOf(HeldPart(0L, 10L, file), HeldPart(10L, 10L, file))))
    }

    // ── failure handling ──────────────────────────────────────────────────────

    @Test
    fun `a missing object is not retried`() = runTest {
        val dir = tempDir("xfer-404")
        val dest = dir.resolve("a.bin")
        val host = Host(payload).apply { forced = HttpStatusCode.NotFound }

        val failed = runCatching {
            streaming(mapOf(URL to host)).fetch(Transfer(URL, dest, payloadSha1, payload.size.toLong()))
        }

        assertTrue(failed.isFailure)
        assertEquals(1, host.ranges.size, "a 404 was asked for again, which is backoff spent on a certainty")
    }

    @Test
    fun `a busy host is retried`() = runTest {
        val dir = tempDir("xfer-503")
        val dest = dir.resolve("a.bin")
        val host = Host(payload).apply { failNext = 2 }

        streaming(mapOf(URL to host)).fetch(Transfer(URL, dest, payloadSha1, payload.size.toLong()))

        assertContentEquals(payload, Files.readAllBytes(dest))
        assertEquals(3, host.ranges.size)
    }

    @Test
    fun `a mirror is tried only after the first source has spent its retries`() = runTest {
        val dir = tempDir("xfer-mirror")
        val dest = dir.resolve("a.bin")
        val primary = Host(payload).apply { forced = HttpStatusCode.ServiceUnavailable }
        val mirror = Host(payload)

        streaming(mapOf(URL to primary, MIRROR to mirror)).fetch(
            Transfer(URL, dest, payloadSha1, payload.size.toLong(), mirrors = listOf(MIRROR))
        )

        assertContentEquals(payload, Files.readAllBytes(dest))
        assertEquals(3, primary.ranges.size, "the primary was abandoned before its retries were spent")
        assertEquals(1, mirror.ranges.size)
    }

    // ── sets and skipping ─────────────────────────────────────────────────────

    @Test
    fun `a set is fetched and reported to completion`() = runTest {
        val dir = tempDir("xfer-set")
        val hosts = HashMap<String, Host>()
        val transfers = (1..5).map { i ->
            val url = "$URL/$i"
            hosts[url] = Host(payload)
            Transfer(url, dir.resolve("f$i.bin"), payloadSha1, payload.size.toLong())
        }
        var last: TransferProgress? = null

        val moved = streaming(hosts).fetchAll(transfers) { last = it }

        assertEquals(5 * payload.size.toLong(), moved)
        transfers.forEach { assertContentEquals(payload, Files.readAllBytes(it.dest)) }
        assertEquals(5, last?.filesDone, "the final report did not account for every file")
        assertEquals(5 * payload.size.toLong(), last?.done)
    }

    @Test
    fun `a file that is already right is left alone`() = runTest {
        val dir = tempDir("xfer-skip")
        val dest = dir.resolve("a.bin")
        Files.write(dest, payload)
        val host = Host(payload)

        val moved = streaming(mapOf(URL to host)).fetch(Transfer(URL, dest, payloadSha1, payload.size.toLong()))

        assertEquals(0L, moved)
        assertEquals(0, host.ranges.size, "an intact file was fetched again")
    }

    @Test
    fun `skipping by size does not hash the file`() = runTest {
        val dir = tempDir("xfer-skip-size")
        val dest = dir.resolve("a.bin")
        // Right length, wrong content: the trade a content-addressed store makes to
        // avoid re-hashing thousands of objects on every launch.
        Files.write(dest, ByteArray(payload.size) { 0x11 })
        val host = Host(payload)

        val moved = streaming(mapOf(URL to host)).fetch(
            Transfer(URL, dest, payloadSha1, payload.size.toLong(), skip = SkipIfPresent.BySize)
        )

        assertEquals(0L, moved)
        assertEquals(0, host.ranges.size)
    }

    private companion object {
        const val URL = "https://host.test/object"
        const val MIRROR = "https://mirror.test/object"
    }
}

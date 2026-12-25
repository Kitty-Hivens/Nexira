package dev.hivens.launcher.smrt

import dev.hivens.pack.content.Switched
import dev.hivens.pack.content.PendingVariants
import dev.hivens.test.testTransferEngine
import dev.hivens.core.api.dto.smrt.SmrtPackManifest
import dev.hivens.http.HttpClientProvider
import dev.hivens.transfer.KeptDownloads
import dev.hivens.packs.api.UpdatePlan
import dev.hivens.launcher.modrinth.ModrinthClient
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.utils.io.ByteReadChannel
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import java.io.IOException
import java.nio.file.FileSystems
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.PosixFilePermission
import java.security.MessageDigest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SmrtSyncServiceTest {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val temps = mutableListOf<Path>()

    @AfterTest
    fun cleanup() = temps.forEach { it.toFile().deleteRecursively() }

    private fun tempDir(p: String) = Files.createTempDirectory(p).also { temps.add(it) }

    private fun sha1(b: ByteArray) = MessageDigest.getInstance("SHA-1").digest(b).joinToString("") { "%02x".format(it) }

    private val reqBytes = "REQUIRED".toByteArray()
    private val optBytes = "OPTIONAL".toByteArray()

    private fun manifest() = """
        {"schema_version":2,"pack_id":"test","pack_version":"1","generated_at":"now",
         "minecraft":{"version":"1.20.1"},"loader":{"name":"fabric","version":"0.19.2"},"java":{"major":17},
         "mods":[
           {"filename":"req.jar","sha1":"${sha1(reqBytes)}","size_bytes":${reqBytes.size},"required":true,"source":{"type":"smrt_static","url":"$REQ_URL"}},
           {"filename":"opt.jar","sha1":"${sha1(optBytes)}","size_bytes":${optBytes.size},"required":false,"default_enabled":false,"source":{"type":"smrt_static","url":"$OPT_URL"}}
         ],"assets":[]}
    """.trimIndent()

    /**
     * The build the caller picked. sync places what it is handed rather than
     * fetching a pack's current manifest, which is the whole point: an install of
     * an older build used to record that build and download the newest one.
     */
    private fun parsed(text: String = manifest()) =
        json.decodeFromString(SmrtPackManifest.serializer(), text)

    /**
     * [failDownloads] cuts the first N mod-file responses the way a middlebox cuts a
     * transfer: the request is answered and the body then fails to arrive. The
     * manifest is always served, since a pack that cannot be described never gets as
     * far as touching the directory.
     */
    private fun syncService(failDownloads: Int = 0): SmrtSyncService {
        var cuts = failDownloads
        return serviceWith(
            MockEngine { req ->
                when (req.url.toString()) {
                    MANIFEST_URL -> respond(manifest(), HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
                    REQ_URL, OPT_URL -> {
                        if (cuts > 0) {
                            cuts--
                            throw IOException("stream was reset: PROTOCOL_ERROR")
                        }
                        val bytes = if (req.url.toString() == REQ_URL) reqBytes else optBytes
                        respond(ByteReadChannel(bytes), HttpStatusCode.OK)
                    }
                    else -> respond("missing ${req.url}", HttpStatusCode.NotFound)
                }
            }
        )
    }

    /**
     * Serves the mod bodies with the range semantics a static host has: no range
     * gets the whole object, an offset inside it gets a 206 with the remainder, and
     * an offset at or past the end gets a 416, since there is nothing left to send.
     * [seenRanges] collects the offsets asked for, which is how a test tells a
     * resumed transfer from one that quietly started over.
     *
     * [ignoreRanges] answers every request with the whole object instead, the way a
     * host with no range support does.
     */
    private fun rangeAwareService(
        seenRanges: MutableList<Long> = mutableListOf(),
        ignoreRanges: Boolean = false,
    ): SmrtSyncService = serviceWith(
        MockEngine { req ->
            val url = req.url.toString()
            val bytes = when (url) {
                REQ_URL -> reqBytes
                OPT_URL -> optBytes
                else -> null
            }
            when {
                url == MANIFEST_URL ->
                    respond(manifest(), HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
                bytes == null -> respond("missing $url", HttpStatusCode.NotFound)
                else -> {
                    val from = req.headers[HttpHeaders.Range]
                        ?.removePrefix("bytes=")?.substringBefore('-')?.toLongOrNull() ?: 0L
                    if (from > 0L) seenRanges += from
                    when {
                        ignoreRanges || from == 0L -> respond(ByteReadChannel(bytes), HttpStatusCode.OK)
                        from >= bytes.size -> respond("", HttpStatusCode.RequestedRangeNotSatisfiable)
                        else -> respond(
                            ByteReadChannel(bytes.copyOfRange(from.toInt(), bytes.size)),
                            HttpStatusCode.PartialContent,
                        )
                    }
                }
            }
        }
    )

    private fun serviceWith(
        engine: MockEngine,
        kept: KeptDownloads? = null,
    ): SmrtSyncService {
        val provider = HttpClientProvider { HttpClient(engine) }
        val modrinth = ModrinthClient(provider, testTransferEngine(provider), json)
        return SmrtSyncService(modrinth, testTransferEngine(provider, kept))
    }

    /** Asked after the address, each mod an earlier attempt had would cost the request that finds its address. */
    @Test
    fun `a mod an unfinished install left is taken before anybody is asked where it is`() = runTest {
        val root = tempDir("kept")
        val kept = KeptDownloads(root.resolve("kept"))
        Files.createDirectories(root.resolve("kept"))
        Files.write(root.resolve("kept").resolve("sha1-${sha1(reqBytes)}"), reqBytes)
        val asked = mutableListOf<String>()
        val service = serviceWith(
            MockEngine { req ->
                asked += req.url.toString()
                respond("down", HttpStatusCode.NotFound)
            },
            kept = kept,
        )
        val dir = root.resolve("instance").also { kept.watch(it) }

        service.sync(
            parsed(
                """
                {"schema_version":2,"pack_id":"test","pack_version":"1","generated_at":"now",
                 "minecraft":{"version":"1.20.1"},"loader":{"name":"fabric","version":"0.19.2"},"java":{"major":17},
                 "mods":[{"filename":"req.jar","sha1":"${sha1(reqBytes)}","size_bytes":${reqBytes.size},"required":true,
                          "source":{"type":"modrinth","project_id":"P","version_id":"V"}}],
                 "assets":[]}
                """.trimIndent(),
            ),
            dir,
        )

        assertContentEquals(reqBytes, Files.readAllBytes(dir.resolve("mods/req.jar")))
        assertEquals(emptyList(), asked)
    }

    // ── Assets the pack owns ──────────────────────────────────────────────────

    private val serversBytes = "MIRROR-SERVER-LIST".toByteArray()

    private fun assetManifest() = """
        {"schema_version":2,"pack_id":"test","pack_version":"1","generated_at":"now",
         "minecraft":{"version":"1.20.1"},"loader":{"name":"fabric","version":"0.19.2"},"java":{"major":17},
         "mods":[],
         "assets":[
           {"dest":"servers.dat","sha1":"${sha1(serversBytes)}","size_bytes":${serversBytes.size},"required":true,"source":{"type":"smrt_static","url":"$SERVERS_URL"}}
         ]}
    """.trimIndent()

    private fun assetService(): SmrtSyncService = serviceWith(
        MockEngine { req ->
            when (req.url.toString()) {
                MANIFEST_URL -> respond(assetManifest(), HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
                SERVERS_URL -> respond(ByteReadChannel(serversBytes), HttpStatusCode.OK)
                else -> respond("missing ${req.url}", HttpStatusCode.NotFound)
            }
        }
    )

    /**
     * The mirror ships the server list on purpose, so a pack that names it must be
     * able to deliver it. A name-based exemption used to skip any listed path that
     * already existed on disk, which meant the pack's own `servers.dat` never
     * arrived after the first install -- the exemption belongs to the `clients/`
     * path, where there is no baseline to reason with.
     */
    @Test
    fun `the pack delivers its own server list over an existing one`() = runTest {
        val dir = tempDir("asset-owned")
        Files.writeString(dir.resolve("servers.dat"), "STALE")

        assetService().sync(parsed(assetManifest()), dir)

        assertContentEquals(
            serversBytes,
            Files.readAllBytes(dir.resolve("servers.dat")),
            "an asset the pack names must land even when a file is already there",
        )
    }

    // ── Resource packs the player may switch off ─────────────────────────────

    private val rpBytes = "FAITHFUL".toByteArray()
    private val rpDest = "resourcepacks/faithful-1.zip"

    private fun switchableManifest() = """
        {"schema_version":2,"pack_id":"test","pack_version":"1","generated_at":"now",
         "minecraft":{"version":"1.20.1"},"loader":{"name":"fabric","version":"0.19.2"},"java":{"major":17},
         "mods":[],
         "assets":[
           {"dest":"$rpDest","sha1":"${sha1(rpBytes)}","size_bytes":${rpBytes.size},"required":false,"source":{"type":"smrt_static","url":"$RP_URL"}},
           {"dest":"servers.dat","sha1":"${sha1(serversBytes)}","size_bytes":${serversBytes.size},"required":true,"source":{"type":"smrt_static","url":"$SERVERS_URL"}}
         ]}
    """.trimIndent()

    private fun switchableService(rpFetches: MutableList<String> = mutableListOf()): SmrtSyncService = serviceWith(
        MockEngine { req ->
            when (req.url.toString()) {
                RP_URL -> {
                    rpFetches += req.url.toString()
                    respond(ByteReadChannel(rpBytes), HttpStatusCode.OK)
                }
                SERVERS_URL -> respond(ByteReadChannel(serversBytes), HttpStatusCode.OK)
                else -> respond("missing ${req.url}", HttpStatusCode.NotFound)
            }
        }
    )

    @Test
    fun `a resource pack the player switched off is placed off, and a repair keeps it off without fetching it again`() = runTest {
        val dir = tempDir("asset-off")
        val fetches = mutableListOf<String>()
        val service = switchableService(fetches)
        val off = mapOf(rpDest to false)

        service.sync(parsed(switchableManifest()), dir, switches = off)

        assertFalse(Files.exists(dir.resolve(rpDest)), "the game would list it under its own name")
        assertContentEquals(rpBytes, Files.readAllBytes(dir.resolve("$rpDest.disabled")))

        val report = service.verifyAndRepair(dir, parsed(switchableManifest()), switches = off)

        assertTrue(report.failed.isEmpty())
        assertFalse(Files.exists(dir.resolve(rpDest)), "a repair used to put the pack's copy back beside the one switched off")
        assertEquals(1, fetches.size, "the copy under the off name is the pack's bytes and is not fetched again")
    }

    @Test
    fun `switching a pack's resource pack moves it between its names and leaves a required asset alone`() = runTest {
        val dir = tempDir("asset-relabel")
        val service = switchableService()
        val m = parsed(switchableManifest())
        service.sync(m, dir)

        assertTrue(Switched(dir).apply(mapOf(rpDest to false, "servers.dat" to false)).isEmpty())
        assertTrue(Files.exists(dir.resolve("$rpDest.disabled")))
        assertTrue(Files.exists(dir.resolve("servers.dat")), "a required asset has no off")

        Switched(dir).apply(mapOf(rpDest to true))
        assertTrue(Files.exists(dir.resolve(rpDest)))
        assertFalse(Files.exists(dir.resolve("$rpDest.disabled")))
    }

    @Test
    fun `an update to a new build of a switched-off resource pack lands it off and takes the old one away`() = runTest {
        val dir = tempDir("asset-update")
        Files.createDirectories(dir.resolve("resourcepacks"))
        Files.write(dir.resolve("$rpDest.disabled"), "OLD".toByteArray())
        val nextDest = "resourcepacks/faithful-2.zip"
        val target = parsed(switchableManifest().replace(rpDest, nextDest))

        switchableService().applyUpdate(
            dir,
            target,
            UpdatePlan(toAdd = listOf(nextDest, "servers.dat"), toDelete = listOf(rpDest)),
            switches = mapOf(nextDest to false),
        )

        assertTrue(Files.exists(dir.resolve("$nextDest.disabled")))
        assertFalse(Files.exists(dir.resolve(nextDest)))
        assertFalse(Files.exists(dir.resolve("$rpDest.disabled")), "the retired build goes under its off name too")
    }

    /**
     * The player switched a resource pack off while it was optional, and the next
     * build makes it required with the same bytes. The scan finds the bytes under
     * the off name and plans nothing, so it is the placement that has to move it:
     * the pass over the names skipped anything not switchable and left it off for good,
     * while the Content tab drew it on and locked.
     */
    @Test
    fun `a required resource pack found switched off is moved back on, by an update and by a repair, without fetching it`() = runTest {
        val required = parsed(switchableManifest().replace("\"required\":false", "\"required\":true"))
        for (run in listOf("update", "repair")) {
            val dir = tempDir("asset-required-$run")
            Files.createDirectories(dir.resolve("resourcepacks"))
            Files.write(dir.resolve("$rpDest.disabled"), rpBytes)
            Files.write(dir.resolve("servers.dat"), serversBytes)
            val fetches = mutableListOf<String>()
            val service = switchableService(fetches)

            when (run) {
                "update" -> service.applyUpdate(dir, required, UpdatePlan())
                else -> service.verifyAndRepair(dir, required)
            }

            assertContentEquals(rpBytes, Files.readAllBytes(dir.resolve(rpDest)), run)
            assertFalse(Files.exists(dir.resolve("$rpDest.disabled")), "$run: no copy left under the off name")
            assertTrue(fetches.isEmpty(), "$run: the bytes were already there")
        }
    }

    @Test
    fun `a plain sync keeps the loader cache it finds under mods`() = runTest {
        // The regression this pins: the ordinary sync path removed any loadable file
        // outside mods/ root, which took out Connector's remapped-jar cache on every
        // single sync -- silently, at the cost of a full remap next launch.
        val dir = tempDir("cache-kept")
        val service = syncService()
        service.sync(parsed(), dir)
        Files.createDirectories(dir.resolve("mods/.connector"))
        Files.write(dir.resolve("mods/.connector/bobby_mapped.jar"), "CACHE".toByteArray())

        service.sync(parsed(), dir)

        assertTrue(
            Files.exists(dir.resolve("mods/.connector/bobby_mapped.jar")),
            "a loader's own cache is not foreign content",
        )
        assertTrue(Files.exists(dir.resolve("mods/req.jar")), "the pack itself is untouched")
    }

    @Test
    fun `optional default-off lands as disabled, required stays active`() = runTest {
        val dir = tempDir("sync")
        syncService().sync(parsed(), dir)
        assertTrue(Files.exists(dir.resolve("mods/req.jar")), "required mod active")
        assertFalse(Files.exists(dir.resolve("mods/opt.jar")), "default-off optional not active")
        assertTrue(Files.exists(dir.resolve("mods/opt.jar.disabled")), "default-off optional placed as .disabled")
    }

    @Test
    fun `a choice activates an otherwise default-off optional`() = runTest {
        val dir = tempDir("sync2")
        syncService().sync(parsed(), dir, switches = mapOf("mods/req.jar" to true, "mods/opt.jar" to true))
        assertTrue(Files.exists(dir.resolve("mods/opt.jar")), "user-enabled optional is active")
        assertFalse(Files.exists(dir.resolve("mods/opt.jar.disabled")), "no leftover .disabled variant")
    }

    // --- a broken transfer must not cost the instance its contents ---

    @Test
    fun `a cut transfer is retried rather than failing the pack`() = runTest {
        val dir = tempDir("sync-retry")
        syncService(failDownloads = 2).sync(parsed(), dir)
        assertTrue(Files.exists(dir.resolve("mods/req.jar")), "the retry completed the transfer")
    }

    @Test
    fun `a partial left behind is continued rather than refetched`() = runTest {
        val dir = tempDir("sync-resume")
        val mods = Files.createDirectories(dir.resolve("mods"))
        // What a transfer cut mid-body leaves: the head of the object in the partial
        // the commit moves from.
        Files.write(mods.resolve("req.jar.part"), reqBytes.copyOfRange(0, 4))

        val ranges = mutableListOf<Long>()
        rangeAwareService(ranges).sync(parsed(), dir)

        assertContentEquals(reqBytes, Files.readAllBytes(mods.resolve("req.jar")), "resumed file")
        assertTrue(4L in ranges, "the transfer did not ask to continue from the partial")
    }

    @Test
    fun `a partial the host will not continue is dropped instead of failing every attempt`() = runTest {
        val dir = tempDir("sync-416")
        val mods = Files.createDirectories(dir.resolve("mods"))
        // A transfer that reached the last byte but never got committed -- killed
        // launcher, crash, a commit that could not take the lock. The offset is at
        // the end of the object, so the host answers 416 and keeps answering it for
        // as long as the partial decides the offset.
        Files.write(mods.resolve("req.jar.part"), reqBytes + "TRAILING".toByteArray())

        rangeAwareService().sync(parsed(), dir)

        assertContentEquals(reqBytes, Files.readAllBytes(mods.resolve("req.jar")), "refetched file")
    }

    // --- verify and repair ---

    @Test
    fun `repair on an untouched install reports everything intact and fetches nothing`() = runTest {
        val dir = tempDir("repair-clean")
        val service = syncService()
        service.sync(parsed(), dir)
        val manifest = json.decodeFromString(SmrtPackManifest.serializer(), manifest())

        val report = service.verifyAndRepair(dir, manifest)

        assertEquals(2, report.checked, "both mods were not accounted for")
        assertEquals(2, report.intact)
        assertEquals(0L, report.bytesFetched, "an intact pack cost network traffic")
    }

    @Test
    fun `repair replaces a mod that was damaged on disk`() = runTest {
        val dir = tempDir("repair-damaged")
        val service = syncService()
        service.sync(parsed(), dir)
        val manifest = json.decodeFromString(SmrtPackManifest.serializer(), manifest())

        // What a bad sector, a truncating copy or a half-finished manual edit leaves.
        Files.write(dir.resolve("mods/req.jar"), "DAMAGED!".toByteArray())

        val report = service.verifyAndRepair(dir, manifest)

        assertContentEquals(reqBytes, Files.readAllBytes(dir.resolve("mods/req.jar")), "the mod was not restored")
        assertEquals(listOf("req.jar"), report.repaired)
        assertEquals(1, report.intact, "the untouched optional was not counted as intact")
    }

    @Test
    fun `repair puts back a mod that was deleted outright`() = runTest {
        val dir = tempDir("repair-missing")
        val service = syncService()
        service.sync(parsed(), dir)
        val manifest = json.decodeFromString(SmrtPackManifest.serializer(), manifest())
        Files.delete(dir.resolve("mods/req.jar"))

        val report = service.verifyAndRepair(dir, manifest)

        assertContentEquals(reqBytes, Files.readAllBytes(dir.resolve("mods/req.jar")))
        assertEquals(listOf("req.jar"), report.repaired)
    }

    @Test
    fun `a host that ignores the range restarts the transfer instead of appending`() = runTest {
        val dir = tempDir("sync-no-range")
        val mods = Files.createDirectories(dir.resolve("mods"))
        Files.write(mods.resolve("req.jar.part"), reqBytes.copyOfRange(0, 4))

        rangeAwareService(ignoreRanges = true).sync(parsed(), dir)

        // Appending to a partial the response already contains would land 12 bytes
        // and fail the sha1; the partial has to be thrown away instead.
        assertContentEquals(reqBytes, Files.readAllBytes(mods.resolve("req.jar")), "file written from zero")
    }

    @Test
    fun `a failed sync leaves what was already installed`() = runTest {
        val dir = tempDir("sync-keep")
        val mods = Files.createDirectories(dir.resolve("mods"))
        Files.writeString(mods.resolve("foreign.jar"), "from another source")

        // Every attempt is cut, so the sync gives up.
        val failed = runCatching { syncService(failDownloads = Int.MAX_VALUE).sync(parsed(), dir) }
        assertTrue(failed.isFailure, "the sync was expected to fail")
        assertTrue(
            Files.exists(mods.resolve("foreign.jar")),
            "a failed install destroyed content it had not replaced",
        )
    }

    @Test
    fun `a completed sync drops the foreign content it replaced`() = runTest {
        val dir = tempDir("sync-drop")
        val mods = Files.createDirectories(dir.resolve("mods"))
        Files.writeString(mods.resolve("foreign.jar"), "from another source")
        Files.createDirectories(mods.resolve("nested")).also {
            Files.writeString(it.resolve("buried.jar"), "nested payload")
        }

        syncService().sync(parsed(), dir)

        assertFalse(Files.exists(mods.resolve("foreign.jar")), "foreign jar survived a completed sync")
        // Nothing reads `mods/nested/`, so what sits in it is a mod's belongings
        // rather than a way to run code. The sweep stopped claiming otherwise when
        // holding that line meant meeting a new mechanism on every launch.
        assertTrue(Files.exists(mods.resolve("nested/buried.jar")), "a mod's own directory is not swept")
        assertTrue(Files.exists(mods.resolve("req.jar")), "the pack's own mod is in place")
    }

    @Test
    fun `a completed sync drops a foreign zip too`() = runTest {
        // A pack may target 1.7.10 -- the legacy Forge resolver takes whatever
        // Minecraft version it is asked for -- and that loader discovers
        // `(.+).(zip|jar)$` out of mods/. Pruning only .jar left a loadable
        // file behind on exactly those packs.
        val dir = tempDir("sync-drop-zip")
        // Synced once first, so the instance is already marked mirror-sourced.
        // Without that the next sync counts as a source change and takes the
        // drop-everything branch, which removes the file whatever its
        // extension -- the test would pass without exercising the orphan prune
        // at all.
        syncService().sync(parsed(), dir)
        val mods = dir.resolve("mods")
        Files.writeString(mods.resolve("foreign.zip"), "loadable on 1.7.10")

        syncService().sync(parsed(), dir)

        assertFalse(Files.exists(mods.resolve("foreign.zip")), "foreign zip survived a completed sync")
        assertTrue(Files.exists(mods.resolve("req.jar")), "the pack's own mod is in place")
    }

    private companion object {
        const val MIRROR_BASE = "https://mirror.test"
        const val MANIFEST_URL = "https://mirror.test/v1/packs/test/manifest"
        const val REQ_URL = "https://mirror.test/req.jar"
        const val OPT_URL = "https://mirror.test/opt.jar"
        const val SERVERS_URL = "https://mirror.test/servers.dat"
        const val RP_URL = "https://mirror.test/faithful.zip"
        const val CF_URL = "https://edge.forgecdn.test/files/2920/433/served.jar"
        const val GH_URL = "https://github.test/Kitty-Hivens/hidemymods/releases/download/v0.2.0/hidemymods-1.7.10.jar"
    }

    // --- mods a pack pins on CurseForge ---

    private val cfBytes = "CURSEFORGE".toByteArray()

    /**
     * Both shapes the mirror emits for a CurseForge pin: the ids with the link it
     * resolved at build time, and the ids alone for a project whose author has
     * turned off third-party distribution.
     */
    private fun curseforgeManifest() = """
        {"schema_version":2,"pack_id":"test","pack_version":"1","generated_at":"now",
         "minecraft":{"version":"1.12.2"},"loader":{"name":"forge","version":"14.23.5.2860"},"java":{"major":8},
         "mods":[
           {"filename":"served.jar","sha1":"${sha1(cfBytes)}","size_bytes":${cfBytes.size},"required":true,
            "source":{"type":"curseforge","project_id":69162,"file_id":2920433,"url":"$CF_URL"}},
           {"filename":"withheld.jar","sha1":"${sha1(reqBytes)}","size_bytes":${reqBytes.size},"required":true,
            "source":{"type":"curseforge","project_id":1,"file_id":2}}
         ],"assets":[]}
    """.trimIndent()

    private fun curseforgeService(): SmrtSyncService = serviceWith(
        MockEngine { req ->
            when (req.url.toString()) {
                CF_URL -> respond(ByteReadChannel(cfBytes), HttpStatusCode.OK)
                else -> respond("missing ${req.url}", HttpStatusCode.NotFound)
            }
        }
    )

    /**
     * The defect this pins: a type the sealed class did not know folded to the
     * unknown sentinel, and the install skipped every mod pinned on CurseForge
     * without failing anything. The link is the mirror's own, resolved when the
     * build was made, so nothing here talks to CurseForge or needs a key for it.
     */
    @Test
    fun `a mod pinned on curseforge is fetched from the link the mirror resolved`() = runTest {
        val dir = tempDir("curseforge")

        curseforgeService().sync(parsed(curseforgeManifest()), dir)

        assertContentEquals(cfBytes, Files.readAllBytes(dir.resolve("mods/served.jar")))
    }

    /**
     * An entry the mirror may name and may not serve. It is skipped the way an
     * unsupported type is, rather than failing the sync, so the rest of the pack
     * still installs and the one file that cannot be fetched is the only thing
     * missing.
     */
    @Test
    fun `a curseforge entry with no link is skipped and the rest of the pack lands`() = runTest {
        val dir = tempDir("curseforge-withheld")

        curseforgeService().sync(parsed(curseforgeManifest()), dir)

        assertFalse(Files.exists(dir.resolve("mods/withheld.jar")), "there is nowhere to fetch it from")
        assertTrue(Files.exists(dir.resolve("mods/served.jar")), "the entry that can be served still lands")
    }

    /**
     * The manifest names the address, so it can name a plaintext one, or a device on
     * the player's own network. The bytes are pinned either way. What is refused is
     * the request, which used to go out on the manifest's say-so.
     */
    @Test
    fun `an entry the manifest puts at a plaintext address is never requested`() = runTest {
        val dir = tempDir("plaintext")
        val requested = mutableListOf<String>()
        val service = serviceWith(
            MockEngine { req ->
                requested += req.url.toString()
                when (req.url.toString()) {
                    REQ_URL -> respond(ByteReadChannel(reqBytes), HttpStatusCode.OK)
                    else -> respond(ByteReadChannel(optBytes), HttpStatusCode.OK)
                }
            }
        )
        val manifest = parsed(manifest().replace(OPT_URL, "http://192.168.0.1/opt.jar"))

        service.sync(manifest, dir, switches = mapOf("mods/opt.jar" to true))

        assertEquals(listOf(REQ_URL), requested)
        assertFalse(Files.exists(dir.resolve("mods/opt.jar")), "nothing is fetched from a plaintext address")
        assertTrue(Files.exists(dir.resolve("mods/req.jar")), "the rest of the pack still lands")
    }

    /**
     * The repair used to report such a pack whole. `plan` answered "nothing to
     * fetch" for an entry it was already right about and for one it could never
     * obtain, the two arrived as the same null, and everything outside the suspect
     * list was counted intact. So the one button a player presses when a pack looks
     * wrong told them it was fine, with the mod still missing.
     */
    @Test
    fun `repair reports an entry nobody may serve rather than counting it intact`() = runTest {
        val dir = tempDir("curseforge-repair")
        val service = curseforgeService()
        val manifest = parsed(curseforgeManifest())
        service.sync(manifest, dir)

        val report = service.verifyAndRepair(dir, manifest)

        assertEquals(2, report.checked)
        assertEquals(1, report.intact, "only the entry that could be placed is intact")
        assertEquals(setOf("withheld.jar"), report.failed.keys, "named the way the engine names its own failures")
        assertTrue(
            report.failed.getValue("withheld.jar").contains("third-party distribution"),
            "the reason has to say which of the two skips this was, got: ${report.failed.getValue("withheld.jar")}",
        )
    }

    /**
     * The log tells the player to install such a mod by hand. Having done so they
     * are owed silence: the file matches what the manifest names, and a pass that
     * asked about the source before looking at the disk called their pack broken
     * for a mod that was sitting right there.
     */
    @Test
    fun `an entry installed by hand counts as intact even though nothing could fetch it`() = runTest {
        val dir = tempDir("curseforge-by-hand")
        val service = curseforgeService()
        val manifest = parsed(curseforgeManifest())
        service.sync(manifest, dir)

        // What the player is told to do: put the file there themselves.
        Files.write(dir.resolve("mods/withheld.jar"), reqBytes)

        val report = service.verifyAndRepair(dir, manifest)

        assertEquals(2, report.intact, "both entries are the bytes the manifest names")
        assertTrue(report.failed.isEmpty(), "nothing is missing, so nothing is unresolved")
    }

    // --- mods pinned to a GitHub release ---

    private val ghBytes = "GITHUB-RELEASE-ASSET".toByteArray()

    private fun githubManifest() = """
        {"schema_version":2,"pack_id":"test","pack_version":"1","generated_at":"now",
         "minecraft":{"version":"1.7.10"},"loader":{"name":"forge","version":"10.13.4.1614"},"java":{"major":8},
         "mods":[
           {"filename":"hidemymods.jar","sha1":"${sha1(ghBytes)}","size_bytes":${ghBytes.size},"required":true,
            "source":{"type":"github","repo":"Kitty-Hivens/hidemymods","tag":"v0.2.0",
                      "asset":"hidemymods-1.7.10.jar","url":"$GH_URL"}}
         ],"assets":[]}
    """.trimIndent()

    /**
     * A release asset is public, so the manifest carries the finished link and the
     * install path has nothing to resolve. The point of the test is that the entry
     * reaches the transfer at all: before the variant existed it folded to the
     * unknown sentinel and `plan` skipped it without failing anything.
     */
    @Test
    fun `a mod pinned to a github release is fetched from the link the manifest carries`() = runTest {
        val dir = tempDir("github-release")
        val service = serviceWith(
            MockEngine { req ->
                when (req.url.toString()) {
                    GH_URL -> respond(ByteReadChannel(ghBytes), HttpStatusCode.OK)
                    else -> respond("missing ${req.url}", HttpStatusCode.NotFound)
                }
            }
        )

        service.sync(parsed(githubManifest()), dir)

        assertContentEquals(ghBytes, Files.readAllBytes(dir.resolve("mods/hidemymods.jar")))
    }

    // --- the roster is published whole, or the previous one stands ---

    /**
     * The roster is the next launch's delete list, and nothing in it carries a count
     * or a digest, so a prefix of it reads as a shorter pack and the sweep removes
     * the mods whose names did not survive. Written through the atomic path, a
     * reader sees either the whole new list or the whole old one, and never the
     * temp file the publish went through.
     */
    @Test
    fun `the roster is published atomically and leaves no partial beside it`() = runTest {
        val dir = tempDir("roster-atomic")
        syncService().sync(parsed(), dir)

        val roster = dir.resolve(".nexira-mods")
        assertTrue(Files.isRegularFile(roster), "the roster is written")
        assertEquals(
            setOf("req.jar", "req.jar.disabled", "opt.jar", "opt.jar.disabled"),
            Files.readAllLines(roster).filter { it.isNotBlank() }.toSet(),
            "every name the pack declares survives the publish",
        )
        assertFalse(
            Files.exists(dir.resolve(".nexira-mods.tmp")),
            "the temp file the atomic publish goes through is renamed, not left behind",
        )
        assertFalse(Files.exists(dir.resolve(".nexira-sync-source.tmp")), "same for the source marker")
    }

    // --- a stale variant a holder would not release ---

    /**
     * The case the dropped result hid: the player turns an optional mod off, the
     * pack then updates it, and the active jar is what has to go. A holder that
     * outlives the retry leaves it there, the new copy lands beside it under the
     * disabled name, the pass over the names declines because both names exist, and the roster
     * names both on purpose so the sweep takes neither. The mod loads next launch
     * as though the toggle never happened.
     *
     * Asking again after the transfers is what fixes it, since whatever held the
     * file has had the length of a download to let go.
     */
    @Test
    fun `a stale active variant is dropped on the second pass once its holder lets go`() = runTest {
        val dir = tempDir("stale-second-pass")
        val service = syncService()
        // Installed with the optional ON, so the active jar exists.
        service.sync(parsed(), dir, switches = mapOf("mods/req.jar" to true, "mods/opt.jar" to true))
        assertTrue(Files.exists(dir.resolve("mods/opt.jar")), "the optional starts active")

        // Now switched off. The active jar is the stale variant this has to remove.
        service.sync(parsed(), dir, switches = mapOf("mods/req.jar" to true, "mods/opt.jar" to false))

        assertFalse(
            Files.exists(dir.resolve("mods/opt.jar")),
            "a mod the player turned off must not be left loading under its active name",
        )
        assertTrue(Files.exists(dir.resolve("mods/opt.jar.disabled")), "and it is kept under the name nothing loads")
    }

    // --- what a held file could not do waits for the next launch ---

    /**
     * Holds `mods/` the way a running game holds its jars on Windows: nothing in it
     * can be renamed or removed. POSIX only, and not as root, which the mode bits
     * do not bind.
     */
    private inline fun whileModsHeld(dir: Path, block: () -> Unit): Boolean {
        if (!FileSystems.getDefault().supportedFileAttributeViews().contains("posix")) return false
        val mods = dir.resolve("mods")
        val perms = Files.getPosixFilePermissions(mods)
        Files.setPosixFilePermissions(mods, setOf(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_EXECUTE))
        try {
            if (Files.isWritable(mods)) return false
            block()
        } finally {
            Files.setPosixFilePermissions(mods, perms)
        }
        return true
    }

    private val optOnly get() = parsed().mods

    /**
     * A switch made while the game ran used to be promised for "the next launch's
     * sync", and a launch runs no sync. The mod went on loading until something
     * else happened to switch it.
     */
    @Test
    fun `a switch the game held is carried out at the next launch`() = runTest {
        val dir = tempDir("pending-move")
        val service = syncService()
        service.sync(parsed(), dir, switches = mapOf("mods/req.jar" to true, "mods/opt.jar" to true))

        var deferred = emptyList<String>()
        val held = whileModsHeld(dir) {
            deferred = Switched(dir).apply(mapOf("mods/req.jar" to true, "mods/opt.jar" to false))
        }
        if (!held) return@runTest
        assertEquals(listOf("opt.jar"), deferred)
        assertTrue(Files.exists(dir.resolve("mods/opt.jar")), "still loading while held")

        val owed = PendingVariants.settleLocked(dir)

        assertTrue(owed.isEmpty())
        assertFalse(Files.exists(dir.resolve("mods/opt.jar")), "the mod the player switched off no longer loads")
        assertTrue(Files.exists(dir.resolve("mods/opt.jar.disabled")))
        assertFalse(Files.exists(dir.resolve(PendingVariants.FILE_NAME)), "nothing is left owed")
    }

    @Test
    fun `a later switch that lands clears what an earlier one left pending`() = runTest {
        val dir = tempDir("pending-cleared")
        val service = syncService()
        service.sync(parsed(), dir, switches = mapOf("mods/req.jar" to true, "mods/opt.jar" to true))
        val held = whileModsHeld(dir) {
            Switched(dir).apply(mapOf("mods/req.jar" to true, "mods/opt.jar" to false))
        }
        if (!held) return@runTest

        // The player changes their mind once the game is closed.
        Switched(dir).apply(mapOf("mods/req.jar" to true, "mods/opt.jar" to true))
        PendingVariants.settleLocked(dir)

        assertTrue(Files.exists(dir.resolve("mods/opt.jar")), "the older choice must not come back and switch it off")
        assertFalse(Files.exists(dir.resolve(PendingVariants.FILE_NAME)))
    }

    /**
     * The game keeps a selected resource pack's zip open, and on Windows that refuses
     * the rename while it runs. The refusal was only logged and said to wait for the
     * next sync, so after the restart the pack loaded while the record said off.
     */
    @Test
    fun `a resource pack switch the game held is carried out at the next launch`() = runTest {
        val dir = tempDir("pending-asset")
        val service = switchableService()
        val m = parsed(switchableManifest())
        service.sync(m, dir)
        if (!FileSystems.getDefault().supportedFileAttributeViews().contains("posix")) return@runTest
        val packs = dir.resolve("resourcepacks")
        val perms = Files.getPosixFilePermissions(packs)
        Files.setPosixFilePermissions(packs, setOf(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_EXECUTE))
        val deferred = try {
            if (Files.isWritable(packs)) return@runTest
            Switched(dir).apply(mapOf(rpDest to false))
        } finally {
            Files.setPosixFilePermissions(packs, perms)
        }
        assertEquals(listOf(rpDest), deferred)
        assertTrue(Files.exists(dir.resolve(rpDest)), "still on while held")

        assertTrue(PendingVariants.settleLocked(dir).isEmpty())

        assertFalse(Files.exists(dir.resolve(rpDest)), "the pack the player switched off no longer loads")
        assertTrue(Files.exists(dir.resolve("$rpDest.disabled")))
        assertFalse(Files.exists(dir.resolve(PendingVariants.FILE_NAME)))
    }

}

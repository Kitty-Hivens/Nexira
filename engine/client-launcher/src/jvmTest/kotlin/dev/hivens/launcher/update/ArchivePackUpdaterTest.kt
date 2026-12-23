package dev.hivens.launcher.update

import dev.hivens.core.api.interfaces.IPackRepository
import dev.hivens.packs.api.CompatChange
import dev.hivens.packs.api.UpdateCheck
import dev.hivens.packs.api.UpdateDirection
import dev.hivens.packs.api.UpdateOutcome
import dev.hivens.http.HttpClientProvider
import dev.hivens.launch.IJavaManager
import dev.hivens.launch.api.loader.LoaderChoice
import dev.hivens.launch.api.loader.LoaderProfile
import dev.hivens.launch.api.loader.LoaderResolver
import dev.hivens.launch.runtime.RuntimeProvisioner
import dev.hivens.launch.runtime.loader.LoaderRegistry
import dev.hivens.launch.runtime.loader.LoadersBrought
import dev.hivens.launcher.mrpack.MrpackInstaller
import dev.hivens.launcher.mrpack.MrpackSource
import dev.hivens.launcher.record.PackFileRecord
import dev.hivens.launcher.smrt.SmrtSyncService
import dev.hivens.launcher.smrt.SyncStraySweep
import dev.hivens.launcher.modrinth.ModrinthClient
import dev.hivens.launcher.sources.EngineSources
import dev.hivens.packs.api.PackInstance
import dev.hivens.test.testTransferEngine
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.utils.io.ByteReadChannel
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.io.path.readText
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json

/**
 * The archive updater against a source that publishes `.mrpack` builds: which build is the
 * installed one when several share a number, what an update across loader families does to
 * the pack's files and the player's, and how the builds are ordered.
 */
class ArchivePackUpdaterTest {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val temps = mutableListOf<Path>()

    @AfterTest
    fun cleanup() = temps.forEach { it.toFile().deleteRecursively() }

    private fun tempDir(prefix: String): Path = Files.createTempDirectory(prefix).also { temps.add(it) }

    private fun sha1(b: ByteArray) = MessageDigest.getInstance("SHA-1").digest(b).joinToString("") { "%02x".format(it) }

    private class Repo : IPackRepository {
        val map = LinkedHashMap<String, PackInstance>()
        private val flow = MutableStateFlow<List<PackInstance>>(emptyList())
        override fun observe(): StateFlow<List<PackInstance>> = flow
        override suspend fun list() = map.values.toList()
        override suspend fun get(id: String) = map[id]
        override suspend fun put(instance: PackInstance) {
            map[instance.id] = instance
            flow.value = map.values.toList()
        }
        override suspend fun delete(id: String) {
            map.remove(id)
            flow.value = map.values.toList()
        }
    }

    /** A source in memory: its builds, and the archive bytes behind each url. */
    private class Feed : ArchiveFeed {
        override val sourceName = "Test"
        val builds = mutableListOf<ArchiveBuild>()
        val bytes = HashMap<String, ByteArray>()
        var title: () -> String? = { "Test Pack" }

        override suspend fun builds(packId: String): List<ArchiveBuild> = builds.filter { it.packId == packId }

        override suspend fun download(url: String, target: Path, sha1: String) {
            if (Files.exists(target)) return
            Files.createDirectories(target.parent)
            Files.write(target, bytes[url] ?: throw IOException("GET $url -> HTTP 404"))
        }

        override suspend fun title(packId: String): String? = title()
    }

    /** Loaders that resolve to an empty overlay, so a pack may name Forge or Fabric without the network. */
    private val loaders = object : LoadersBrought {
        override fun resolver(loader: String, mcVersion: String): LoaderResolver = object : LoaderResolver {
            override suspend fun resolve(mcVersion: String, loaderVersion: String) =
                LoaderProfile(libraries = emptyList(), mainClass = "test.$loader.Main", version = loaderVersion)
        }

        override fun choices(mcVersion: String): List<LoaderChoice> = emptyList()
    }

    private val java = object : IJavaManager {
        override suspend fun getJavaPath(version: String): Path = Path.of("/bin/java")
        override suspend fun getJavaPathForMajor(javaMajor: Int, onProgress: (String) -> Unit): Path = Path.of("/bin/java")
    }

    private val client = "CLIENT".toByteArray()
    private val emptyIndex = """{"objects":{}}"""

    /** Every jar the test packs list, by url. */
    private val jars = mapOf(
        "$CDN/forge-mod.jar" to "FORGE-MOD".toByteArray(),
        "$CDN/fabric-mod.jar" to "FABRIC-MOD".toByteArray(),
        "$CDN/shared.jar" to "SHARED".toByteArray(),
    )

    private inner class Harness {
        private val jsonH = headersOf(HttpHeaders.ContentType, "application/json")
        private val engine = MockEngine { r ->
            val u = r.url.toString()
            jars[u]?.let { return@MockEngine respond(ByteReadChannel(it), HttpStatusCode.OK) }
            when (u) {
                MC -> respond("""{"versions":[{"id":"1.20.1","url":"$MCV"}]}""", HttpStatusCode.OK, jsonH)
                MCV -> respond(
                    """{"assetIndex":{"id":"8","sha1":"${sha1(emptyIndex.toByteArray())}","size":${emptyIndex.length},"url":"$AI"},
                    "downloads":{"client":{"sha1":"${sha1(client)}","size":${client.size},"url":"$CL"}},"libraries":[]}""",
                    HttpStatusCode.OK, jsonH,
                )
                AI -> respond(emptyIndex, HttpStatusCode.OK, jsonH)
                CL -> respond(ByteReadChannel(client), HttpStatusCode.OK)
                else -> respond("missing", HttpStatusCode.NotFound)
            }
        }
        private val provider = HttpClientProvider { HttpClient(engine) }
        private val transfers = testTransferEngine(provider)
        val dataDir = tempDir("archive-updater")
        val repo = Repo()
        val feed = Feed()
        private val provisioner = RuntimeProvisioner(
            librariesDir = tempDir("libs"), assetsDir = tempDir("assets"), clientProvider = provider,
            transfers = transfers, json = json, loaderRegistry = LoaderRegistry(loaders), osName = "Linux",
            versionManifestUrl = MC, resourcesBaseUrl = "https://resources.test",
        )
        val installer = MrpackInstaller(transfers, json, java, provisioner, repo, dataDir)
        val snapshots = PackSnapshotService(dataDir, json)
        val updater = ArchivePackUpdater(
            feed, installer, repo, snapshots, ApplyJournal(dataDir, json), dataDir,
            SyncStraySweep(SmrtSyncService(ModrinthClient(provider, transfers, json), transfers)),
        )

        fun clientDir(instance: PackInstance): Path = dataDir.resolve("instances").resolve(instance.instanceDirName)

        /**
         * Publishes a build: an archive for [loader] (`forge`, `fabric` or null for vanilla) placing [mods], listed
         * under [id] with the label [number].
         */
        fun publish(
            id: String,
            number: String,
            date: String,
            loader: String?,
            mods: List<String>,
            listedLoaders: List<String> = listOfNotNull(loader),
        ): ArchiveBuild {
            val archive = archive(number, loader, mods)
            val url = "$CDN/$id.mrpack"
            feed.bytes[url] = archive
            val build = ArchiveBuild(
                id = id, packId = PACK, versionNumber = number, versionType = "release", datePublished = date,
                gameVersions = listOf("1.20.1"), loaders = listedLoaders, changelog = null,
                archive = ArchiveFile(url, sha1(archive)),
            )
            feed.builds += build
            return build
        }

        /** Installs [build] the way the source's install does, its build key recorded. */
        suspend fun install(build: ArchiveBuild): PackInstance {
            val file = tempDir("installed").resolve("p.mrpack")
            Files.write(file, feed.bytes.getValue(build.archive!!.url))
            return installer.install(file, MrpackSource(EngineSources.Modrinth, PACK, build.versionNumber, buildKey = build.id))
        }

        private fun archive(number: String, loader: String?, mods: List<String>): ByteArray {
            val file = tempDir("pack").resolve("p.mrpack")
            val dep = when (loader) {
                "forge" -> ""","forge":"47.2.0""""
                "fabric" -> ""","fabric-loader":"0.15.0""""
                null -> ""
                else -> error(loader)
            }
            val files = mods.joinToString(",") { name ->
                val b = jars.getValue("$CDN/$name")
                """{"path":"mods/$name","hashes":{"sha1":"${sha1(b)}"},"downloads":["$CDN/$name"],"fileSize":${b.size}}"""
            }
            val index = """{"formatVersion":1,"game":"minecraft","versionId":"$number","name":"P",
                "dependencies":{"minecraft":"1.20.1"$dep},"files":[$files]}"""
            ZipOutputStream(Files.newOutputStream(file)).use { z ->
                z.putNextEntry(ZipEntry("modrinth.index.json")); z.write(index.toByteArray()); z.closeEntry()
            }
            return Files.readAllBytes(file)
        }
    }

    // -- which build is the installed one ---------------------------------------------------------

    /**
     * Modrinth publishes one version per loader under one number. The versions screen hands back the build it
     * drew, and the apply compared labels only: the sibling of the installed build read as "already current"
     * and the switch did nothing at all.
     */
    @Test
    fun `a switch to the other loader's build of the installed number is applied, not refused as current`() = runTest {
        val h = Harness()
        val forge = h.publish("b-forge", "1.0.0", "2026-01-01T00:00:00Z", "forge", listOf("forge-mod.jar"))
        h.publish("b-fabric", "1.0.0", "2026-01-01T00:00:01Z", "fabric", listOf("fabric-mod.jar"))
        val installed = h.install(forge)

        val preview = h.updater.previewSwitch(installed, "b-fabric")
        assertIs<UpdateCheck.Available>(preview)
        assertEquals("b-fabric", preview.targetKey)
        assertEquals(UpdateDirection.Unknown, preview.direction, "a row of the same version is neither newer nor older")
        assertEquals(CompatChange.LoaderSwap, preview.compat)

        val outcome = h.updater.applyUpdate(h.repo.get(installed.id)!!, "b-fabric", null)
        assertIs<UpdateOutcome.Applied>(outcome)
        val after = h.repo.get(installed.id)!!
        assertEquals("b-fabric", after.installedBuildKey)
        assertEquals("fabric", after.cachedManifest?.loaderName)
        assertTrue(Files.exists(h.clientDir(after).resolve("mods/fabric-mod.jar")))
        assertFalse(Files.exists(h.clientDir(after).resolve("mods/forge-mod.jar")))
    }

    @Test
    fun `the installed build asked for by its key is up to date and applies nothing`() = runTest {
        val h = Harness()
        val forge = h.publish("b-forge", "1.0.0", "2026-01-01T00:00:00Z", "forge", listOf("forge-mod.jar"))
        h.publish("b-fabric", "1.0.0", "2026-01-01T00:00:01Z", "fabric", listOf("fabric-mod.jar"))
        val installed = h.install(forge)

        assertEquals(UpdateCheck.UpToDate, h.updater.previewSwitch(installed, "b-forge"))
        assertEquals(UpdateOutcome.AlreadyCurrent, h.updater.applyUpdate(installed, "b-forge", null))
    }

    /** The unattended pass reads the label: a newer row of the installed number is no update to move to on its own. */
    @Test
    fun `a newest build that carries the installed number is up to date for the unattended pass`() = runTest {
        val h = Harness()
        val forge = h.publish("b-forge", "1.0.0", "2026-01-01T00:00:00Z", "forge", listOf("forge-mod.jar"))
        h.publish("b-fabric", "1.0.0", "2026-01-01T00:00:01Z", "fabric", listOf("fabric-mod.jar"))
        val installed = h.install(forge)

        assertEquals(UpdateCheck.UpToDate, h.updater.checkForUpdate(installed, forceRefresh = false))
        assertEquals(UpdateOutcome.AlreadyCurrent, h.updater.applyUpdate(installed, null, null))
    }

    @Test
    fun `a switch is newer or older by the listing's order`() = runTest {
        val h = Harness()
        h.publish("b1", "1.0.0", "2026-01-01T00:00:00Z", "fabric", listOf("shared.jar"))
        val middle = h.publish("b2", "2.0.0", "2026-02-01T00:00:00Z", "fabric", listOf("shared.jar"))
        h.publish("b3", "3.0.0", "2026-03-01T00:00:00Z", "fabric", listOf("shared.jar"))
        val installed = h.install(middle)

        assertEquals(UpdateDirection.Newer, (h.updater.previewSwitch(installed, "b3") as UpdateCheck.Available).direction)
        assertEquals(UpdateDirection.Older, (h.updater.previewSwitch(installed, "b1") as UpdateCheck.Available).direction)
        assertEquals(CompatChange.Same, (h.updater.previewSwitch(installed, "b3") as UpdateCheck.Available).compat)
    }

    // -- Forge to Fabric ------------------------------------------------------------------------------

    /**
     * A pack that moves from Forge to Fabric: the pack's own Forge jars go, the Fabric build's arrive and the
     * instance records the new loader. The jar the player added for Forge stays where it is, named in the check
     * so the move can be warned about, and the snapshot taken before the move puts Forge back.
     */
    @Test
    fun `a Forge pack updated onto a Fabric build retires the pack's jars and only names the player's`() = runTest {
        val h = Harness()
        val v1 = h.publish("v1", "1.0.0", "2026-01-01T00:00:00Z", "forge", listOf("forge-mod.jar", "shared.jar"))
        h.publish("v2", "2.0.0", "2026-02-01T00:00:00Z", "fabric", listOf("fabric-mod.jar", "shared.jar"))
        val installed = h.install(v1)
        val dir = h.clientDir(installed)
        Files.writeString(dir.resolve("mods/mine-for-forge.jar"), "MINE")
        Files.writeString(dir.resolve("mods/notes.txt"), "not a mod")

        val check = h.updater.checkForUpdate(installed, forceRefresh = false)
        assertIs<UpdateCheck.Available>(check)
        assertEquals(CompatChange.LoaderSwap, check.compat)
        assertEquals(listOf("mods/mine-for-forge.jar"), h.updater.keptForeignMods(installed, check), "the player's jar is named, the pack's and a text file are not")

        assertIs<UpdateOutcome.Applied>(h.updater.applyUpdate(h.repo.get(installed.id)!!, null, null))
        val after = h.repo.get(installed.id)!!
        assertEquals("fabric", after.cachedManifest?.loaderName)
        assertEquals("2.0.0", after.pinnedPackVersion)
        assertFalse(Files.exists(dir.resolve("mods/forge-mod.jar")), "the pack's Forge jar is retired")
        assertEquals("FABRIC-MOD", dir.resolve("mods/fabric-mod.jar").readText())
        assertEquals("SHARED", dir.resolve("mods/shared.jar").readText())
        assertEquals("MINE", dir.resolve("mods/mine-for-forge.jar").readText(), "the player's jar is only warned about")

        val snapshot = h.updater.listSnapshots(after).first()
        val back = h.updater.rollback(after, snapshot.id)
        assertEquals("forge", back.cachedManifest?.loaderName, "the rollback puts the loader back with the files")
        assertEquals("FORGE-MOD", dir.resolve("mods/forge-mod.jar").readText())
        assertFalse(Files.exists(dir.resolve("mods/fabric-mod.jar")))
        assertEquals("MINE", dir.resolve("mods/mine-for-forge.jar").readText())
    }

    @Test
    fun `an update that keeps the loader names no foreign mods`() = runTest {
        val h = Harness()
        val v1 = h.publish("v1", "1.0.0", "2026-01-01T00:00:00Z", "fabric", listOf("shared.jar"))
        h.publish("v2", "2.0.0", "2026-02-01T00:00:00Z", "fabric", listOf("fabric-mod.jar"))
        val installed = h.install(v1)
        Files.writeString(h.clientDir(installed).resolve("mods/mine.jar"), "MINE")

        val check = h.updater.checkForUpdate(installed, forceRefresh = false) as UpdateCheck.Available
        assertEquals(emptyList(), h.updater.keptForeignMods(installed, check))
    }

    /**
     * Without a record of what the installed version placed, an update retires nothing. Across a loader swap
     * that is every Forge jar beside the Fabric build, so it is refused before anything is written.
     */
    @Test
    fun `a loader swap with no baseline is refused and leaves the instance as it was`() = runTest {
        val h = Harness()
        val v1 = h.publish("v1", "1.0.0", "2026-01-01T00:00:00Z", "forge", listOf("forge-mod.jar"))
        val v2 = h.publish("v2", "2.0.0", "2026-02-01T00:00:00Z", "fabric", listOf("fabric-mod.jar"))
        val installed = h.install(v1)
        val dir = h.clientDir(installed)
        Files.delete(dir.resolve(PackFileRecord.FILE_NAME))
        val archive = tempDir("v2").resolve("p.mrpack").also { Files.write(it, h.feed.bytes.getValue(v2.archive!!.url)) }

        val e = assertFailsWith<IOException> { h.installer.update(installed, archive) }
        assertTrue("forge" in e.message.orEmpty() && "fabric" in e.message.orEmpty(), e.message)
        assertEquals("FORGE-MOD", dir.resolve("mods/forge-mod.jar").readText())
        assertFalse(Files.exists(dir.resolve("mods/fabric-mod.jar")), "nothing of the new build was written")
        assertEquals("forge", h.repo.get(installed.id)!!.cachedManifest?.loaderName)
    }

    @Test
    fun `a loader swap whose old archive can still be read updates without a record`() = runTest {
        val h = Harness()
        val v1 = h.publish("v1", "1.0.0", "2026-01-01T00:00:00Z", "forge", listOf("forge-mod.jar"))
        h.publish("v2", "2.0.0", "2026-02-01T00:00:00Z", "fabric", listOf("fabric-mod.jar"))
        val installed = h.install(v1)
        val dir = h.clientDir(installed)
        Files.delete(dir.resolve(PackFileRecord.FILE_NAME))

        assertIs<UpdateOutcome.Applied>(h.updater.applyUpdate(installed, null, null))
        assertFalse(Files.exists(dir.resolve("mods/forge-mod.jar")), "the old archive was the baseline")
        assertTrue(Files.exists(dir.resolve("mods/fabric-mod.jar")))
    }

    /** A build may list several loaders: one that runs the installed loader among them does not swap it. */
    @Test
    fun `a build listing the installed loader among several is no loader swap`() = runTest {
        val h = Harness()
        val v1 = h.publish("v1", "1.0.0", "2026-01-01T00:00:00Z", "fabric", listOf("shared.jar"))
        h.publish("v2", "2.0.0", "2026-02-01T00:00:00Z", "fabric", listOf("shared.jar"), listedLoaders = listOf("quilt", "fabric"))
        val installed = h.install(v1)

        val check = h.updater.checkForUpdate(installed, forceRefresh = false) as UpdateCheck.Available
        assertEquals(CompatChange.Same, check.compat)
    }

    // -- ordering and refusals ---------------------------------------------------------------------

    /** Dates compared as text rank `10:30+03:00` (07:30 UTC) above `10:00Z`, and a fraction of a second below none. */
    @Test
    fun `builds rank by the moment they were published, not by the text of the date`() = runTest {
        val h = Harness()
        val v1 = h.publish("v1", "1.0.0", "2026-05-01T06:00:00Z", "fabric", listOf("shared.jar"))
        h.publish("v2", "2.0.0", "2026-05-01T10:30:00+03:00", "fabric", listOf("shared.jar"))
        h.publish("v3", "3.0.0", "2026-05-01T10:00:00Z", "fabric", listOf("shared.jar"))
        h.publish("v4", "4.0.0", "2026-05-01T10:00:00.500Z", "fabric", listOf("shared.jar"))
        val installed = h.install(v1)

        assertEquals(listOf("4.0.0", "3.0.0", "2.0.0", "1.0.0"), h.updater.availableBuilds(installed).map { it.versionNumber })
        assertEquals("4.0.0", (h.updater.checkForUpdate(installed, forceRefresh = false) as UpdateCheck.Available).toVersion)
    }

    @Test
    fun `asking for a build the source does not list fails and names it`() = runTest {
        val h = Harness()
        val v1 = h.publish("v1", "1.0.0", "2026-01-01T00:00:00Z", "fabric", listOf("shared.jar"))
        val installed = h.install(v1)

        val e = assertFailsWith<IOException> { h.updater.applyUpdate(installed, "nope", null) }
        assertTrue("nope" in e.message.orEmpty(), e.message)
        assertEquals(UpdateCheck.UpToDate, h.updater.previewSwitch(installed, "nope"))
    }

    @Test
    fun `an archive that downloads as nothing is refused before the zip reader sees it`() = runTest {
        val h = Harness()
        val v1 = h.publish("v1", "1.0.0", "2026-01-01T00:00:00Z", "fabric", listOf("shared.jar"))
        val v2 = h.publish("v2", "2.0.0", "2026-02-01T00:00:00Z", "fabric", listOf("fabric-mod.jar"))
        val installed = h.install(v1)
        h.feed.bytes[v2.archive!!.url] = ByteArray(0)

        val e = assertFailsWith<IOException> { h.updater.applyUpdate(installed, null, null) }
        assertTrue("downloaded nothing" in e.message.orEmpty(), e.message)
        assertTrue(Files.exists(h.clientDir(installed).resolve("mods/shared.jar")))
    }

    @Test
    fun `a blank or failing title is no name`() = runTest {
        val h = Harness()
        val ref = h.install(h.publish("v1", "1.0.0", "2026-01-01T00:00:00Z", null, listOf("shared.jar"))).packRef
        h.feed.title = { "  " }
        assertNull(h.updater.sourceName(ref))
        h.feed.title = { throw IOException("offline") }
        assertNull(h.updater.sourceName(ref))
        h.feed.title = { "Pack" }
        assertEquals("Pack", h.updater.sourceName(ref))
    }

    private companion object {
        const val PACK = "proj"
        const val CDN = "https://cdn.test"
        const val MC = "https://piston-meta.test/manifest.json"
        const val MCV = "https://piston-meta.test/1.20.1.json"
        const val AI = "https://piston-meta.test/assets/8.json"
        const val CL = "https://piston-data.test/client.jar"
    }
}

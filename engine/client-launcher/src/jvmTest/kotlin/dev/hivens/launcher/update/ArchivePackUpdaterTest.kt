package dev.hivens.launcher.update

import dev.hivens.http.HttpClientProvider
import dev.hivens.launch.IJavaManager
import dev.hivens.launch.api.loader.LoaderChoice
import dev.hivens.launch.api.loader.LoaderResolver
import dev.hivens.launch.runtime.RuntimeProvisioner
import dev.hivens.launch.runtime.loader.LoaderRegistry
import dev.hivens.launch.runtime.loader.LoadersBrought
import dev.hivens.launcher.mrpack.MrpackInstaller
import dev.hivens.launcher.mrpack.MrpackSource
import dev.hivens.pack.apply.ApplyJournal
import dev.hivens.pack.apply.PackSnapshotService
import dev.hivens.pack.content.ModRoster
import dev.hivens.pack.content.PackFileRecord
import dev.hivens.packs.api.CompatChange
import dev.hivens.packs.api.PackInstance
import dev.hivens.packs.api.PackOrigin
import dev.hivens.packs.api.PackReference
import dev.hivens.packs.api.PackRepository
import dev.hivens.packs.api.UpdateCheck
import dev.hivens.packs.api.UpdateDirection
import dev.hivens.packs.api.UpdateOutcome
import dev.hivens.packs.api.latest
import dev.hivens.test.testTransferEngine
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import io.mockk.clearMocks
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.io.path.name
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json

/**
 * The builds of a source that publishes archives, told apart: several of one number, one per loader and Minecraft version,
 * in several channels. Every build ships one mod named after its id, so what is in `mods/` says which builds were put there.
 */
class ArchivePackUpdaterTest {

    private val json = Json { ignoreUnknownKeys = true }
    private val temps = mutableListOf<Path>()

    @AfterTest
    fun cleanup() = temps.forEach { it.toFile().deleteRecursively() }

    private fun tempDir(prefix: String): Path = Files.createTempDirectory(prefix).also { temps.add(it) }

    private class Repo : PackRepository {
        val map = LinkedHashMap<String, PackInstance>()
        override fun observe(): StateFlow<List<PackInstance>> = MutableStateFlow(map.values.toList())
        override suspend fun list(): List<PackInstance> = map.values.toList()
        override suspend fun get(id: String): PackInstance? = map[id]
        override suspend fun put(instance: PackInstance) { map[instance.id] = instance }
        override suspend fun delete(id: String) { map.remove(id) }
    }

    private val java = object : IJavaManager {
        override suspend fun getJavaPathForMajor(javaMajor: Int, onProgress: (String) -> Unit): Path = Path.of("/bin/java")
    }

    private val brought = object : LoadersBrought {
        override fun resolver(loader: String, mcVersion: String): LoaderResolver? = null
        override fun choices(mcVersion: String): List<LoaderChoice> = all()
        override fun all(): List<LoaderChoice> = listOf("forge", "fabric", "quilt").map { LoaderChoice(it, it, "test") }
    }

    private fun build(
        id: String,
        number: String = id,
        on: String,
        minecraft: List<String> = listOf("1.20.1"),
        loaders: List<String> = listOf("fabric"),
        type: String = "release",
    ) = ArchiveBuild(id, PACK, number, type, on, minecraft, loaders, changelog = null, archive = ArchiveFile("https://cdn.test/$id", "sha1"))

    /** The pack as its source lists it, in the order given, and a launcher that installs and updates it. */
    private inner class World(vararg listed: ArchiveBuild) {
        var builds: List<ArchiveBuild> = listed.toList()
        val dataDir = tempDir("data")
        val repo = Repo()
        val runtimes: RuntimeProvisioner = mockk {
            every { loaders } returns LoaderRegistry(brought)
            coEvery { ensureRuntime(any(), any(), any(), any(), any()) } returns mockk()
        }
        val installer = MrpackInstaller(testTransferEngine(HttpClientProvider { HttpClient(MockEngine { respond("", HttpStatusCode.NotFound) }) }), json, java, runtimes, repo, dataDir)

        private val feed = object : ArchiveFeed {
            override val sourceName = "The Shelf"
            override suspend fun builds(packId: String): List<ArchiveBuild> = builds
            override suspend fun download(url: String, target: Path, sha1: String) {
                Files.copy(archive(builds.first { it.archive?.url == url }), target)
            }
            override suspend fun title(packId: String): String = "Pack"
        }
        val updater = ArchivePackUpdater(feed, installer, repo, PackSnapshotService(dataDir, json), ApplyJournal(dataDir, json), dataDir, ModRoster())

        /** The archive of [build]: one mod under the build's id, for the first loader and the last Minecraft version it lists. */
        fun archive(build: ArchiveBuild): Path {
            val file = tempDir("archive").resolve("pack.mrpack")
            val loader = build.loaders.firstOrNull()?.let { ""","$it":"1"""" }.orEmpty()
            ZipOutputStream(Files.newOutputStream(file)).use { zip ->
                zip.putNextEntry(ZipEntry("modrinth.index.json"))
                zip.write("""{"versionId":"${build.versionNumber}","name":"Pack","dependencies":{"minecraft":"${build.minecraft()}"$loader},"files":[]}""".toByteArray())
                zip.putNextEntry(ZipEntry("overrides/mods/${build.id}.jar"))
                zip.write(build.id.toByteArray())
            }
            return file
        }

        private fun ArchiveBuild.minecraft() = gameVersions.last()

        /** The pack put on the build [id], as an install does. [key] false is a pack from before the build was recorded. */
        suspend fun installed(id: String, key: Boolean = true): PackInstance {
            val build = builds.first { it.id == id }
            return installer.install(archive(build), MrpackSource(SHELF, PACK, build.versionNumber, buildKey = id.takeIf { key }))
        }

        /** The same for a pack from before the launcher recorded which files it placed. */
        suspend fun installedLongAgo(id: String, key: Boolean = false): PackInstance =
            installed(id, key).also { Files.delete(folder(it).resolve(PackFileRecord.FILE_NAME)) }

        fun folder(pack: PackInstance): Path = pack.folderIn(dataDir)

        fun mods(pack: PackInstance): Set<String> = Files.list(folder(pack).resolve("mods")).use { s -> s.map { it.name }.toList().toSet() }

        fun now(pack: PackInstance): PackInstance = repo.map.getValue(pack.id)
    }

    // The baseline of a pack with no record of its files

    @Test
    fun `without a record the old files are those of the build for the pack's loader and not of another with its number`() = runTest {
        val w = World(
            build("new", "2.0.0", "2026-03-01T00:00:00Z"),
            build("fabric", "1.0.0", "2026-02-01T00:00:00Z"),
            build("forge", "1.0.0", "2026-01-01T00:00:00Z", loaders = listOf("forge")),
        )
        val pack = w.installedLongAgo("forge")

        assertIs<UpdateOutcome.Applied>(w.updater.applyUpdate(pack, null))

        assertEquals(setOf("new.jar"), w.mods(pack))
    }

    @Test
    fun `without a record the old files are those of the build for the pack's Minecraft`() = runTest {
        val w = World(
            build("new", "2.0.0", "2026-03-01T00:00:00Z"),
            build("later", "1.0.0", "2026-02-01T00:00:00Z", minecraft = listOf("1.21.1")),
            build("earlier", "1.0.0", "2026-01-01T00:00:00Z"),
        )
        val pack = w.installedLongAgo("earlier")

        w.updater.applyUpdate(pack, null)

        assertEquals(setOf("new.jar"), w.mods(pack))
    }

    @Test
    fun `without a record the recorded build says whose the old files are where nothing else can`() = runTest {
        val w = World(
            build("new", "2.0.0", "2026-03-01T00:00:00Z"),
            build("again", "1.0.0", "2026-02-01T00:00:00Z"),
            build("first", "1.0.0", "2026-01-01T00:00:00Z"),
        )
        val pack = w.installedLongAgo("first", key = true)

        w.updater.applyUpdate(pack, null)

        assertEquals(setOf("new.jar"), w.mods(pack))
    }

    @Test
    fun `a pack with no record on a build that cannot be told is refused and left as it was`() = runTest {
        val w = World(
            build("new", "2.0.0", "2026-03-01T00:00:00Z"),
            build("again", "1.0.0", "2026-02-01T00:00:00Z"),
            build("first", "1.0.0", "2026-01-01T00:00:00Z"),
        )
        val pack = w.installedLongAgo("first")

        val refused = assertFailsWith<IOException> { w.updater.applyUpdate(pack, null) }

        assertTrue("1.0.0" in refused.message.orEmpty() && "Reinstall" in refused.message.orEmpty(), refused.message)
        assertEquals(setOf("first.jar"), w.mods(pack))
        assertEquals("1.0.0", w.now(pack).pinnedPackVersion)
    }

    @Test
    fun `another build of the number is no baseline once the installed one is listed no longer`() = runTest {
        val new = build("new", "2.0.0", "2026-03-01T00:00:00Z")
        val again = build("again", "1.0.0", "2026-02-01T00:00:00Z")
        val fabric = build("fabric", "1.0.0", "2026-02-01T00:00:00Z")
        val w = World(new, again, build("first", "1.0.0", "2026-01-01T00:00:00Z"), build("forge", "1.0.0", "2026-01-01T00:00:00Z", loaders = listOf("forge")))
        val recorded = w.installedLongAgo("first", key = true)
        val forge = w.installedLongAgo("forge")

        w.builds = listOf(new, again)
        assertFailsWith<IOException>("the recorded build is gone") { w.updater.applyUpdate(recorded, null) }
        w.builds = listOf(new, fabric)
        assertFailsWith<IOException>("what is left is for another loader") { w.updater.applyUpdate(forge, null) }

        assertEquals(setOf("first.jar"), w.mods(recorded))
        assertEquals(setOf("forge.jar"), w.mods(forge))
    }

    // Another build of the installed number

    @Test
    fun `a build picked by hand is another build even under the installed number`() = runTest {
        val w = World(
            build("fabric", "1.0.0", "2026-02-01T00:00:00Z"),
            build("forge", "1.0.0", "2026-01-01T00:00:00Z", loaders = listOf("forge")),
        )
        val pack = w.installed("forge")

        val check = assertIs<UpdateCheck.Available>(w.updater.previewSwitch(pack, "fabric"))
        assertEquals("fabric", check.targetKey)
        assertEquals(CompatChange.LoaderSwap, check.compat)
        assertEquals(UpdateDirection.Unknown, check.direction, "neither newer nor older")

        assertIs<UpdateOutcome.Applied>(w.updater.applyUpdate(pack, "fabric"))
        assertEquals(setOf("fabric.jar"), w.mods(pack))
        assertEquals("fabric", w.now(pack).installedBuildKey)

        assertEquals(UpdateCheck.UpToDate, w.updater.previewSwitch(w.now(pack), "fabric"))
        assertEquals(UpdateOutcome.AlreadyCurrent, w.updater.applyUpdate(w.now(pack), "fabric"))
    }

    @Test
    fun `a newer build of the installed number is no update, and the number alone asks for what is installed`() = runTest {
        val w = World(
            build("fabric", "1.0.0", "2026-02-01T00:00:00Z"),
            build("forge", "1.0.0", "2026-01-01T00:00:00Z", loaders = listOf("forge")),
        )
        val pack = w.installed("forge")

        assertEquals(UpdateCheck.UpToDate, w.updater.checkForUpdate(pack))
        assertEquals(UpdateOutcome.AlreadyCurrent, w.updater.applyUpdate(pack, null))
        assertEquals(UpdateCheck.UpToDate, w.updater.previewSwitch(pack, "1.0.0"))
        assertEquals(UpdateOutcome.AlreadyCurrent, w.updater.applyUpdate(pack, "1.0.0"))
        assertEquals("forge", w.updater.availableBuilds(pack).latest()?.id, "the pack has nowhere to go")
    }

    @Test
    fun `a number alone takes the build for the pack's loader`() = runTest {
        val w = World(
            build("fabric2", "2.0.0", "2026-03-01T00:00:00Z"),
            build("forge2", "2.0.0", "2026-02-01T00:00:00Z", loaders = listOf("forge")),
            build("forge1", "1.0.0", "2026-01-01T00:00:00Z", loaders = listOf("forge")),
        )

        assertEquals("forge2", assertIs<UpdateCheck.Available>(w.updater.previewSwitch(w.installed("forge1"), "2.0.0")).targetKey)
    }

    @Test
    fun `an update goes to the build for the pack's loader, whichever of its number was published last`() = runTest {
        val w = World(
            build("forge2", "2.0.0", "2026-03-02T00:00:00Z", loaders = listOf("forge")),
            build("fabric2", "2.0.0", "2026-03-01T00:00:00Z"),
            build("forge1", "1.0.0", "2026-01-02T00:00:00Z", loaders = listOf("forge")),
            build("fabric1", "1.0.0", "2026-01-01T00:00:00Z"),
        )
        val fabric = w.installed("fabric1")
        val check = assertIs<UpdateCheck.Available>(w.updater.checkForUpdate(fabric))
        assertEquals("fabric2" to CompatChange.Same, check.targetKey to check.compat)
        assertEquals("fabric2", w.updater.availableBuilds(fabric).latest()?.id)
        assertIs<UpdateOutcome.Applied>(w.updater.applyUpdate(fabric, null))
        assertEquals(setOf("fabric2.jar"), w.mods(fabric))
        assertEquals("fabric", w.now(fabric).cachedManifest?.loaderName)

        assertEquals("forge2", assertIs<UpdateCheck.Available>(w.updater.checkForUpdate(w.installed("forge1"))).targetKey)
    }

    @Test
    fun `an update to another Minecraft keeps the loader, and one with no build for it goes to the newest`() = runTest {
        val w = World(
            build("forge2", "2.0.0", "2026-03-02T00:00:00Z", minecraft = listOf("1.21.1"), loaders = listOf("forge")),
            build("fabric2", "2.0.0", "2026-03-01T00:00:00Z", minecraft = listOf("1.21.1")),
            build("fabric1", "1.0.0", "2026-01-01T00:00:00Z"),
            build("quilt1", "1.0.0", "2026-01-01T00:00:00Z", loaders = listOf("quilt")),
        )
        assertEquals("fabric2", assertIs<UpdateCheck.Available>(w.updater.checkForUpdate(w.installed("fabric1"))).targetKey)
        assertEquals("forge2", assertIs<UpdateCheck.Available>(w.updater.checkForUpdate(w.installed("quilt1"))).targetKey)
    }

    @Test
    fun `a build for the pack's loader that is less stable is not taken for its number`() = runTest {
        val w = World(
            build("forge2", "2.0.0", "2026-03-02T00:00:00Z", loaders = listOf("forge")),
            build("fabric2", "2.0.0", "2026-03-01T00:00:00Z", type = "beta"),
            build("fabric1", "1.0.0", "2026-01-01T00:00:00Z"),
        )
        assertEquals("forge2", assertIs<UpdateCheck.Available>(w.updater.checkForUpdate(w.installed("fabric1"))).targetKey)
    }

    @Test
    fun `newer and older are told from the installed build and not from another of its number`() = runTest {
        val w = World(
            build("late", "1.0.0", "2026-03-01T00:00:00Z", loaders = listOf("forge")),
            build("between", "1.5.0", "2026-02-01T00:00:00Z"),
            build("early", "1.0.0", "2026-01-01T00:00:00Z"),
        )
        suspend fun direction(pack: PackInstance) = assertIs<UpdateCheck.Available>(w.updater.previewSwitch(pack, "between")).direction

        assertEquals(UpdateDirection.Newer, direction(w.installed("early")))
        assertEquals(UpdateDirection.Older, direction(w.installed("late")))
        assertEquals(UpdateDirection.Unknown, direction(w.installed("early", key = false).copy(cachedManifest = null)), "on either side of it, and nothing says which")
    }

    // The order and what a build runs on

    @Test
    fun `builds are ordered by the moment, and one with no readable date is the last`() = runTest {
        val w = World(
            build("undated", on = "soon"),
            build("offset", on = "2026-01-01T12:30:00+03:00"),
            build("whole", on = "2026-01-01T10:00:00Z"),
            build("half", on = "2026-01-01T10:00:00.5Z"),
        )
        val pack = w.installed("whole")

        assertEquals(listOf("half", "whole", "offset", "undated"), w.updater.availableBuilds(pack).map { it.id })
        assertEquals("half", assertIs<UpdateCheck.Available>(w.updater.checkForUpdate(pack)).targetKey)
    }

    @Test
    fun `a build for several loaders and versions runs on the installed ones where it lists them`() = runTest {
        val w = World(
            build("new", on = "2026-02-01T00:00:00Z", minecraft = listOf("1.20", "1.20.1"), loaders = listOf("quilt", "Fabric")),
            build("old", on = "2026-01-01T00:00:00Z"),
        )
        val pack = w.installed("old")

        assertEquals(CompatChange.Same, assertIs<UpdateCheck.Available>(w.updater.checkForUpdate(pack)).compat)
        val listed = w.updater.availableBuilds(pack).first()
        assertEquals("1.20.1" to "Fabric", listed.minecraftVersion to listed.loaderName)

        val elsewhere = pack.copy(cachedManifest = pack.cachedManifest?.copy(loaderName = "forge"))
        assertEquals(CompatChange.LoaderSwap, assertIs<UpdateCheck.Available>(w.updater.checkForUpdate(elsewhere)).compat)
        val older = pack.copy(cachedManifest = pack.cachedManifest?.copy(minecraftVersion = "1.19.2"))
        assertEquals(CompatChange.McBump, assertIs<UpdateCheck.Available>(w.updater.checkForUpdate(older)).compat)
    }

    // The channel

    private fun channels() = World(
        build("alpha2", on = "2026-05-01T00:00:00Z", type = "alpha"),
        build("beta2", on = "2026-04-01T00:00:00Z", type = "beta"),
        build("release2", on = "2026-03-01T00:00:00Z"),
        build("alpha1", on = "2026-01-03T00:00:00Z", type = "alpha"),
        build("beta1", on = "2026-01-02T00:00:00Z", type = "beta"),
        build("release1", on = "2026-01-01T00:00:00Z"),
    )

    @Test
    fun `a pack is offered builds no less stable than its own`() = runTest {
        val w = channels()
        suspend fun offered(id: String) = (w.updater.checkForUpdate(w.installed(id)) as? UpdateCheck.Available)?.targetKey

        assertEquals("release2", offered("release1"))
        assertEquals(null, offered("release2"), "a newer alpha is no update of a release")
        assertEquals("beta2", offered("beta1"))
        assertEquals("alpha2", offered("alpha1"))
    }

    @Test
    fun `an update with no build named goes where the check says, and the listing marks it as the latest`() = runTest {
        val w = channels()
        val pack = w.installed("release1")

        assertEquals("release2", w.updater.availableBuilds(pack).latest()?.id)
        assertIs<UpdateOutcome.Applied>(w.updater.applyUpdate(pack, null))
        assertEquals(setOf("release2.jar"), w.mods(pack))
        assertEquals(UpdateOutcome.AlreadyCurrent, w.updater.applyUpdate(w.now(pack), null))
    }

    @Test
    fun `a less stable build is offered where the pack has none more stable`() = runTest {
        val w = channels()
        val pack = w.installed("release1")
        w.builds = w.builds.filter { it.versionType != "release" }

        assertEquals("beta2", assertIs<UpdateCheck.Available>(w.updater.checkForUpdate(pack)).targetKey)
    }

    @Test
    fun `a build picked by hand may be of any channel`() = runTest {
        val w = channels()
        val pack = w.installed("release1")

        assertIs<UpdateOutcome.Applied>(w.updater.applyUpdate(pack, "alpha2"))

        assertEquals("alpha2", w.now(pack).installedBuildKey)
    }

    @Test
    fun `the channel is that of the installed build and not of another with its number`() = runTest {
        val w = World(
            build("alpha", "3.0.0", "2026-03-01T00:00:00Z", type = "alpha"),
            build("forge", "1.0.0", "2026-02-01T00:00:00Z", loaders = listOf("forge"), type = "alpha"),
            build("fabric", "1.0.0", "2026-01-01T00:00:00Z"),
        )

        assertEquals(UpdateCheck.UpToDate, w.updater.checkForUpdate(w.installed("fabric", key = false)))
    }

    private fun PackInstance.detached() = copy(packRef = PackReference(PackOrigin.Local, id), forkedFrom = packRef)

    @Test
    fun `a pack put back on its source goes by the channel, and a pinned one to the build for its loader`() = runTest {
        val source = PackReference(SHELF, PACK)
        val w = channels()
        assertEquals("release2", w.updater.previewReattach(w.installed("release1").detached(), source).build)

        val siblings = World(
            build("fabric", "1.0.0", "2026-02-01T00:00:00Z"),
            build("forge", "1.0.0", "2026-01-01T00:00:00Z", loaders = listOf("forge")),
        )
        val pinned = siblings.installed("forge", key = false).detached().copy(followLatest = false)
        assertEquals("forge", siblings.updater.previewReattach(pinned, source).build)
    }

    // A move to the other loader of one number, as a player makes it from the list of versions

    private fun siblings() = World(
        build("fabric", "1.0.0", "2026-02-01T00:00:00Z"),
        build("forge", "1.0.0", "2026-01-01T00:00:00Z", loaders = listOf("forge")),
    )

    @Test
    fun `a move from Forge to Fabric of one number leaves no mod of Forge, and the rollback brings Forge back`() = runTest {
        val w = siblings()
        val pack = w.installed("forge")

        assertIs<UpdateOutcome.Applied>(w.updater.applyUpdate(pack, "fabric"))

        assertEquals(setOf("fabric.jar"), w.mods(pack))
        assertEquals("fabric", w.now(pack).cachedManifest?.loaderName)
        assertEquals("fabric", PackFileRecord.read(w.folder(pack)).keys.single { it.startsWith("mods/") }.removePrefix("mods/").removeSuffix(".jar"))

        val snapshot = w.updater.listSnapshots(w.now(pack)).single()
        w.updater.rollback(w.now(pack), snapshot.id)
        assertEquals(setOf("forge.jar"), w.mods(pack))
        assertEquals("forge", w.now(pack).cachedManifest?.loaderName)
        assertEquals("forge", w.now(pack).installedBuildKey)
    }

    @Test
    fun `a move from Fabric to Forge of one number leaves no mod of Fabric`() = runTest {
        val w = siblings()
        val pack = w.installed("fabric")

        assertIs<UpdateOutcome.Applied>(w.updater.applyUpdate(pack, "forge"))

        assertEquals(setOf("forge.jar"), w.mods(pack))
        assertEquals("forge", w.now(pack).cachedManifest?.loaderName)
    }

    @Test
    fun `the player's own mods stay across a move to the other loader, and only the pack's go`() = runTest {
        val w = siblings()
        val pack = w.installed("forge")
        val mods = w.folder(pack).resolve("mods")
        Files.writeString(mods.resolve("mine.jar"), "mine")
        Files.writeString(mods.resolve("Also Mine.zip"), "mine too")
        Files.createDirectories(mods.resolve("1.20.1"))
        Files.writeString(mods.resolve("1.20.1/nested.jar"), "nested")

        val check = assertIs<UpdateCheck.Available>(w.updater.previewSwitch(pack, "fabric"))
        assertEquals(CompatChange.LoaderSwap, check.compat, "the window warns of them on a swap of the loader")
        assertIs<UpdateOutcome.Applied>(w.updater.applyUpdate(pack, "fabric"))

        assertEquals(setOf("fabric.jar", "mine.jar", "Also Mine.zip", "1.20.1"), w.mods(pack))
        assertEquals("mine", Files.readString(mods.resolve("mine.jar")), "left as the player put it")
        assertEquals("nested", Files.readString(mods.resolve("1.20.1/nested.jar")))
        assertTrue(PackFileRecord.read(w.folder(pack)).keys.none { "mine" in it.lowercase() || "nested" in it }, "never taken for the pack's")
    }

    @Test
    fun `a player's mod stays across a move to the other loader for a pack from before records were kept`() = runTest {
        val w = siblings()
        val pack = w.installedLongAgo("forge", key = true)
        Files.writeString(w.folder(pack).resolve("mods/mine.jar"), "mine")

        assertIs<UpdateOutcome.Applied>(w.updater.applyUpdate(pack, "fabric"))

        assertEquals(setOf("fabric.jar", "mine.jar"), w.mods(pack))
    }

    // A pack on a release, updated as the auto-updater does it

    @Test
    fun `a pack on a release is neither offered nor moved to a newer beta or alpha`() = runTest {
        val w = World(
            build("alpha3", "3.0.0-alpha", "2026-04-01T00:00:00Z", type = "alpha"),
            build("beta3", "3.0.0-beta", "2026-03-01T00:00:00Z", type = "beta"),
            build("release2", "2.0.0", "2026-02-01T00:00:00Z"),
        )
        val pack = w.installed("release2")

        assertEquals(UpdateCheck.UpToDate, w.updater.checkForUpdate(pack))
        assertEquals(UpdateOutcome.AlreadyCurrent, w.updater.applyUpdate(pack, null))
        assertEquals(setOf("release2.jar"), w.mods(pack))
        assertEquals("release2", w.updater.availableBuilds(pack).latest()?.id, "the listing marks no beta or alpha as the latest")
    }

    @Test
    fun `a pack on a release goes to the newer release past newer betas and alphas`() = runTest {
        val w = World(
            build("alpha4", "4.0.0-alpha", "2026-05-01T00:00:00Z", type = "alpha"),
            build("beta4", "4.0.0-beta", "2026-04-01T00:00:00Z", type = "beta"),
            build("release3", "3.0.0", "2026-03-01T00:00:00Z"),
            build("beta3", "3.0.0-beta", "2026-02-15T00:00:00Z", type = "beta"),
            build("release2", "2.0.0", "2026-02-01T00:00:00Z"),
        )
        val pack = w.installed("release2")

        val check = assertIs<UpdateCheck.Available>(w.updater.checkForUpdate(pack))
        assertEquals("release3", check.targetKey)
        assertEquals(UpdateDirection.Newer, check.direction)
        assertIs<UpdateOutcome.Applied>(w.updater.applyUpdate(pack, null))
        assertEquals(setOf("release3.jar"), w.mods(pack))
        assertEquals(UpdateCheck.UpToDate, w.updater.checkForUpdate(w.now(pack)))
    }

    @Test
    fun `the channel Modrinth spells in capitals is still a beta`() = runTest {
        val w = World(
            build("beta3", "3.0.0", "2026-03-01T00:00:00Z", type = "BETA"),
            build("release2", "2.0.0", "2026-02-01T00:00:00Z"),
        )

        assertEquals(UpdateCheck.UpToDate, w.updater.checkForUpdate(w.installed("release2")))
    }

    // The installer's own refusal

    @Test
    fun `a change of the loader with no baseline is refused before anything is written`() = runTest {
        val fabric = build("fabric", on = "2026-02-01T00:00:00Z")
        val w = World(fabric, build("forge", on = "2026-01-01T00:00:00Z", loaders = listOf("forge")))
        val pack = w.installedLongAgo("forge")
        clearMocks(w.runtimes, answers = false)
        val broken = Files.writeString(tempDir("broken").resolve("installed.mrpack"), "no archive")

        assertFailsWith<IOException> { w.installer.update(pack, w.archive(fabric)) }
        assertFailsWith<IOException>("one that cannot be read is none") { w.installer.update(pack, w.archive(fabric), installedArchive = broken) }

        coVerify(exactly = 0) { w.runtimes.ensureRuntime(any(), any(), any(), any(), any()) }
        assertEquals(setOf("forge.jar"), w.mods(pack))
        assertEquals("forge", w.now(pack).cachedManifest?.loaderName)

        w.installer.update(pack, w.archive(fabric), strictMods = true)
        assertEquals("fabric", w.now(pack).cachedManifest?.loaderName, "whoever holds mods/ to the build takes the old ones out")
    }

    private companion object {
        const val PACK = "pack"
        val SHELF = PackOrigin("Shelf")
    }
}
